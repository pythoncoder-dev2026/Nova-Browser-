#include <jni.h>
#include <sys/socket.h>
#include <netinet/in.h>
#include <arpa/inet.h>
#include <fcntl.h>
#include <poll.h>
#include <unistd.h>
#include <sys/system_properties.h>
#include <cerrno>
#include <cstdio>
#include <cstring>
#include <cctype>
#include <string>

#ifndef EXPECTED_CERT_SHA256_HEX
#define EXPECTED_CERT_SHA256_HEX ""
#endif

#ifndef NOVA_PACKAGE_NAME
#define NOVA_PACKAGE_NAME "com.python.Nova"
#endif

namespace {

std::string normalizeHex(const char* raw) {
    std::string out;
    if (!raw) return out;
    for (const char* p = raw; *p != '\0'; ++p) {
        if (*p == ':' || *p == ' ' || *p == '\t' || *p == '\n' || *p == '\r') continue;
        out.push_back(static_cast<char>(std::toupper(static_cast<unsigned char>(*p))));
    }
    return out;
}

bool constantTimeEquals(const std::string& a, const std::string& b) {
    if (a.size() != b.size()) return false;
    unsigned char diff = 0;
    for (size_t i = 0; i < a.size(); ++i) {
        diff |= static_cast<unsigned char>(a[i] ^ b[i]);
    }
    return diff == 0;
}

std::string toUpperHex(const jbyte* data, jsize len) {
    static const char kHex[] = "0123456789ABCDEF";
    std::string out;
    out.reserve(static_cast<size_t>(len) * 2);
    for (jsize i = 0; i < len; ++i) {
        unsigned char b = static_cast<unsigned char>(data[i]);
        out.push_back(kHex[(b >> 4) & 0x0F]);
        out.push_back(kHex[b & 0x0F]);
    }
    return out;
}

bool clearException(JNIEnv* env) {
    if (env->ExceptionCheck()) {
        env->ExceptionClear();
        return true;
    }
    return false;
}

bool checkTracerPid() {
    FILE* f = std::fopen("/proc/self/status", "r");
    if (!f) return false;
    char line[256];
    bool traced = false;
    while (std::fgets(line, sizeof(line), f)) {
        if (std::strncmp(line, "TracerPid:", 10) == 0) {
            const char* p = line + 10;
            while (*p == ' ' || *p == '\t') ++p;
            if (*p != '0' && std::isdigit(static_cast<unsigned char>(*p))) {
                traced = true;
            }
            break;
        }
    }
    std::fclose(f);
    return traced;
}

bool containsCaseInsensitive(const char* haystack, const char* needle) {
    if (!haystack || !needle || *needle == '\0') return false;
    const size_t nLen = std::strlen(needle);
    for (const char* h = haystack; *h != '\0'; ++h) {
        size_t i = 0;
        while (i < nLen && h[i] != '\0' &&
               std::tolower(static_cast<unsigned char>(h[i])) ==
                   std::tolower(static_cast<unsigned char>(needle[i]))) {
            ++i;
        }
        if (i == nLen) return true;
    }
    return false;
}

bool checkProcMapsForHooks() {
    FILE* f = std::fopen("/proc/self/maps", "r");
    if (!f) return false;
    static const char* kSignatures[] = {
        "frida",
        "frida-agent",
        "frida-gadget",
        "linjector",
        "xposed",
        "lsposed",
        "edxposed",
        "substrate",
        "libmemtrack_hook"
    };
    char line[1024];
    bool found = false;
    while (std::fgets(line, sizeof(line), f)) {
        for (const char* sig : kSignatures) {
            if (containsCaseInsensitive(line, sig)) {
                found = true;
                break;
            }
        }
        if (found) break;
    }
    std::fclose(f);
    return found;
}

bool checkFridaPort(int port) {
    int sock = ::socket(AF_INET, SOCK_STREAM, 0);
    if (sock < 0) return false;

    int flags = ::fcntl(sock, F_GETFL, 0);
    if (flags >= 0) ::fcntl(sock, F_SETFL, flags | O_NONBLOCK);

    sockaddr_in addr{};
    addr.sin_family = AF_INET;
    addr.sin_port = htons(static_cast<uint16_t>(port));
    ::inet_pton(AF_INET, "127.0.0.1", &addr.sin_addr);

    int rc = ::connect(sock, reinterpret_cast<sockaddr*>(&addr), sizeof(addr));
    bool open = false;
    if (rc == 0) {
        open = true;
    } else if (errno == EINPROGRESS) {
        pollfd pfd{};
        pfd.fd = sock;
        pfd.events = POLLOUT;
        if (::poll(&pfd, 1, 50) > 0) {
            int err = 0;
            socklen_t len = sizeof(err);
            if (::getsockopt(sock, SOL_SOCKET, SO_ERROR, &err, &len) == 0 && err == 0) {
                open = true;
            }
        }
    }
    ::close(sock);
    return open;
}

bool checkRootIndicators() {
    static const char* kPaths[] = {
        "/system/bin/su",
        "/system/xbin/su",
        "/sbin/su",
        "/system/app/Superuser.apk",
        "/data/local/su",
        "/data/local/bin/su",
        "/data/local/xbin/su",
        "/system/sd/xbin/su",
        "/system/bin/failsafe/su",
        "/su/bin/su",
        "/system/bin/magisk",
        "/sbin/.magisk"
    };
    for (const char* path : kPaths) {
        if (::access(path, F_OK) == 0) return true;
    }
    char tags[PROP_VALUE_MAX] = {0};
    if (__system_property_get("ro.build.tags", tags) > 0) {
        if (std::strstr(tags, "test-keys") != nullptr) return true;
    }
    return false;
}

jobjectArray getSigningCertificates(JNIEnv* env, jobject context, jint sdkInt) {
    jclass ctxClass = env->GetObjectClass(context);
    if (!ctxClass) return nullptr;

    jmethodID getPm = env->GetMethodID(ctxClass, "getPackageManager", "()Landroid/content/pm/PackageManager;");
    jmethodID getPkg = env->GetMethodID(ctxClass, "getPackageName", "()Ljava/lang/String;");
    if (!getPm || !getPkg) {
        env->DeleteLocalRef(ctxClass);
        return nullptr;
    }

    jobject pm = env->CallObjectMethod(context, getPm);
    jstring pkgName = static_cast<jstring>(env->CallObjectMethod(context, getPkg));
    env->DeleteLocalRef(ctxClass);
    if (clearException(env) || !pm || !pkgName) {
        if (pm) env->DeleteLocalRef(pm);
        if (pkgName) env->DeleteLocalRef(pkgName);
        return nullptr;
    }

    const char* pkgUtf = env->GetStringUTFChars(pkgName, nullptr);
    bool pkgMatches = pkgUtf && (std::strcmp(pkgUtf, NOVA_PACKAGE_NAME) == 0);
    if (pkgUtf) env->ReleaseStringUTFChars(pkgName, pkgUtf);
    if (!pkgMatches) {
        env->DeleteLocalRef(pm);
        env->DeleteLocalRef(pkgName);
        return nullptr;
    }

    jclass pmClass = env->GetObjectClass(pm);
    jmethodID getPkgInfo = env->GetMethodID(
        pmClass,
        "getPackageInfo",
        "(Ljava/lang/String;I)Landroid/content/pm/PackageInfo;"
    );
    env->DeleteLocalRef(pmClass);
    if (!getPkgInfo) {
        env->DeleteLocalRef(pm);
        env->DeleteLocalRef(pkgName);
        return nullptr;
    }

    // GET_SIGNING_CERTIFICATES = 0x08000000 (API 28+), GET_SIGNATURES = 0x00000040 (legacy)
    const jint flag = (sdkInt >= 28) ? 0x08000000 : 0x00000040;
    jobject pkgInfo = env->CallObjectMethod(pm, getPkgInfo, pkgName, flag);
    env->DeleteLocalRef(pm);
    env->DeleteLocalRef(pkgName);
    if (clearException(env) || !pkgInfo) {
        if (pkgInfo) env->DeleteLocalRef(pkgInfo);
        return nullptr;
    }

    jclass pkgInfoClass = env->GetObjectClass(pkgInfo);
    jobjectArray certs = nullptr;
    if (sdkInt >= 28) {
        jfieldID signingInfoField = env->GetFieldID(pkgInfoClass, "signingInfo", "Landroid/content/pm/SigningInfo;");
        if (signingInfoField) {
            jobject signingInfo = env->GetObjectField(pkgInfo, signingInfoField);
            if (signingInfo) {
                jclass siClass = env->GetObjectClass(signingInfo);
                jmethodID hasMulti = env->GetMethodID(siClass, "hasMultipleSigners", "()Z");
                jboolean multi = hasMulti ? env->CallBooleanMethod(signingInfo, hasMulti) : JNI_FALSE;
                clearException(env);
                const char* getter = multi ? "getApkContentsSigners" : "getSigningCertificateHistory";
                jmethodID getSigners = env->GetMethodID(siClass, getter, "()[Landroid/content/pm/Signature;");
                if (getSigners) {
                    certs = static_cast<jobjectArray>(env->CallObjectMethod(signingInfo, getSigners));
                    if (clearException(env)) certs = nullptr;
                }
                env->DeleteLocalRef(siClass);
                env->DeleteLocalRef(signingInfo);
            }
        }
    } else {
        jfieldID sigsField = env->GetFieldID(pkgInfoClass, "signatures", "[Landroid/content/pm/Signature;");
        if (sigsField) {
            certs = static_cast<jobjectArray>(env->GetObjectField(pkgInfo, sigsField));
        }
    }
    env->DeleteLocalRef(pkgInfoClass);
    env->DeleteLocalRef(pkgInfo);
    return certs;
}

bool sha256MatchesAny(JNIEnv* env, jobjectArray certs, const std::string& expectedHex) {
    if (!certs) return false;
    jsize count = env->GetArrayLength(certs);
    if (count <= 0) return false;

    jclass mdClass = env->FindClass("java/security/MessageDigest");
    if (!mdClass) return false;
    jmethodID getInstance = env->GetStaticMethodID(mdClass, "getInstance", "(Ljava/lang/String;)Ljava/security/MessageDigest;");
    jmethodID digestMethod = env->GetMethodID(mdClass, "digest", "([B)[B");
    if (!getInstance || !digestMethod) {
        env->DeleteLocalRef(mdClass);
        return false;
    }
    jstring alg = env->NewStringUTF("SHA-256");
    jobject md = env->CallStaticObjectMethod(mdClass, getInstance, alg);
    env->DeleteLocalRef(alg);
    env->DeleteLocalRef(mdClass);
    if (clearException(env) || !md) {
        if (md) env->DeleteLocalRef(md);
        return false;
    }

    bool matched = false;
    for (jsize i = 0; i < count; ++i) {
        jobject sig = env->GetObjectArrayElement(certs, i);
        if (!sig) continue;
        jclass sigClass = env->GetObjectClass(sig);
        jmethodID toByteArray = env->GetMethodID(sigClass, "toByteArray", "()[B");
        env->DeleteLocalRef(sigClass);
        if (toByteArray) {
            auto certBytes = static_cast<jbyteArray>(env->CallObjectMethod(sig, toByteArray));
            if (!clearException(env) && certBytes) {
                auto digestBytes = static_cast<jbyteArray>(env->CallObjectMethod(md, digestMethod, certBytes));
                if (!clearException(env) && digestBytes) {
                    jsize dLen = env->GetArrayLength(digestBytes);
                    jbyte* dPtr = env->GetByteArrayElements(digestBytes, nullptr);
                    if (dPtr) {
                        std::string actualHex = toUpperHex(dPtr, dLen);
                        env->ReleaseByteArrayElements(digestBytes, dPtr, JNI_ABORT);
                        if (constantTimeEquals(actualHex, expectedHex)) {
                            matched = true;
                        }
                    }
                    env->DeleteLocalRef(digestBytes);
                }
                env->DeleteLocalRef(certBytes);
            }
        }
        env->DeleteLocalRef(sig);
        if (matched) break;
    }
    env->DeleteLocalRef(md);
    return matched;
}

}  // namespace

extern "C" {

JNIEXPORT jboolean JNICALL
Java_com_python_Nova_security_NativeSecurity_nativeVerifySignature(
    JNIEnv* env,
    jclass /* clazz */,
    jobject context,
    jint sdkInt
) {
    const std::string expected = normalizeHex(EXPECTED_CERT_SHA256_HEX);
    if (expected.empty()) {
        return JNI_TRUE;  // Skip when EXPECTED_CERT_SHA256 is unset at build time.
    }
    if (!context) return JNI_FALSE;
    jobjectArray certs = getSigningCertificates(env, context, sdkInt);
    if (!certs) return JNI_FALSE;
    bool ok = sha256MatchesAny(env, certs, expected);
    env->DeleteLocalRef(certs);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_python_Nova_security_NativeSecurity_nativeIsDebuggerAttached(
    JNIEnv* /* env */,
    jclass /* clazz */
) {
    return checkTracerPid() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_python_Nova_security_NativeSecurity_nativeIsHookingDetected(
    JNIEnv* /* env */,
    jclass /* clazz */
) {
    if (checkProcMapsForHooks()) return JNI_TRUE;
    if (checkFridaPort(27042) || checkFridaPort(27043)) return JNI_TRUE;
    return JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_python_Nova_security_NativeSecurity_nativeIsRooted(
    JNIEnv* /* env */,
    jclass /* clazz */
) {
    return checkRootIndicators() ? JNI_TRUE : JNI_FALSE;
}

}  // extern "C"
