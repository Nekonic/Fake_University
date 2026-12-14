package kr.ac.woosuk.nwas.crypto;

import java.io.IOException;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.attribute.PosixFilePermission;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

import javax.crypto.Cipher;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 로그인 페이지(common/js/rsa.js = Tom Wu jsbn 스톡)와 호환되는 RSA 공개키 제공/복호화 서비스.
 *
 * <p>원본 규약
 * <ul>
 *   <li>1024비트 RSA, e = 65537 → getExponentHex() 는 항상 "10001"</li>
 *   <li>클라이언트는 PKCS#1 v1.5 type-2 패딩 후 {@code BigInteger.toString(16)} 결과를 그대로 전송한다.
 *       즉 <b>선행 0 니블이 제거된 가변 길이 소문자 hex</b> (실측 252~256자) 이며 256자 고정이 아니다.</li>
 * </ul>
 *
 * <p>키는 프로세스 재기동 후에도 동일해야 브라우저에 캐시된 모듈러스가 계속 유효하므로
 * {@code ${user.home}/.nwas/rsa_key.p8} 에 PKCS#8 DER 로 캐시한다.
 */
@Service
public class RsaKeyService {

    private static final Logger log = LoggerFactory.getLogger(RsaKeyService.class);

    /** 원본과 동일하게 1024비트. */
    private static final int KEY_BITS = 1024;

    /** jsbn 은 exponent 를 parseInt(E,16) 로 읽으므로 2^53 미만이어야 한다. F4 고정. */
    private static final BigInteger PUBLIC_EXPONENT = BigInteger.valueOf(65537L);

    private static final String CACHE_DIR_NAME = ".nwas";
    private static final String CACHE_FILE_NAME = "rsa_key.p8";

    private final KeyPair keyPair;
    private final String modulusHex;
    private final String exponentHex;
    /** k = (modulus.bitLength() + 7) >> 3. 1024비트 → 128. */
    private final int blockSize;

    /**
     * Spring 이 사용하는 생성자.
     *
     * <p>생성자가 둘이지만 어느 쪽에도 {@code @Autowired} 가 없으므로 컨테이너는 기본 생성자를 쓴다.
     */
    public RsaKeyService() {
        this(defaultCachePath());
    }

    /** 테스트용: 캐시 위치를 지정한다. null 이면 캐시하지 않고 매번 새 키를 만든다. */
    public RsaKeyService(Path cachePath) {
        this.keyPair = loadOrCreate(cachePath);
        RSAPublicKey pub = (RSAPublicKey) keyPair.getPublic();
        BigInteger n = pub.getModulus();
        this.blockSize = (n.bitLength() + 7) >> 3;
        // BigInteger.toString(16) 은 소문자이고 선행 0 을 남기지 않는다 —
        // 원본 getRsa.json 샘플(256자, 선행 0 없음)과 동일한 형태.
        this.modulusHex = n.toString(16);
        this.exponentHex = pub.getPublicExponent().toString(16);
    }

    /**
     * 기본 캐시 위치 {@code ${user.home}/.nwas/rsa_key.p8}.
     * 홈 디렉터리가 읽기 전용인 컨테이너를 위해 시스템 프로퍼티 {@code nwas.rsa.key-path} 로 덮어쓸 수 있다.
     */
    private static Path defaultCachePath() {
        String override = System.getProperty("nwas.rsa.key-path");
        if (override != null && !override.trim().isEmpty()) {
            return Paths.get(override.trim());
        }
        return Paths.get(System.getProperty("user.home", "."), CACHE_DIR_NAME, CACHE_FILE_NAME);
    }

    // ------------------------------------------------------------------ 공개 API

    /** 앞자리 0 없는 소문자 hex (1024비트 키에서 256자). */
    public String getModulusHex() {
        return modulusHex;
    }

    /** 항상 "10001". */
    public String getExponentHex() {
        return exponentHex;
    }

    /** RSA 블록 크기(바이트). 1024비트 → 128. */
    public int getBlockSize() {
        return blockSize;
    }

    /**
     * jsbn {@code RSAKey.encrypt()} 가 만든 hex 문자열을 평문(UTF-8)으로 되돌린다.
     *
     * @throws IllegalArgumentException hex 형식 오류 또는 복호화(패딩) 실패
     */
    public String decrypt(String cipherHex) {
        byte[] block = toFixedBlock(cipherHex, blockSize);
        try {
            // Cipher 는 thread-safe 하지 않으므로 호출마다 새로 얻는다.
            Cipher cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding");
            cipher.init(Cipher.DECRYPT_MODE, keyPair.getPrivate());
            return new String(cipher.doFinal(block), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException e) {
            // login.js 는 errorCode "1" 을 받으면 페이지를 reload 해 키를 다시 받아간다.
            throw new IllegalArgumentException("RSA decryption failed", e);
        }
    }

    // ------------------------------------------------------------------ jsbn 호환 정규화

    /**
     * jsbn 의 {@code BigInteger.toString(16)} 산출물을 정확히 k 바이트 블록으로 정규화한다.
     *
     * <p>흡수하는 케이스
     * <ul>
     *   <li>선행 0 니블이 잘려 252/254자로 짧아진 hex → 앞쪽(좌측)을 0x00 으로 채운다</li>
     *   <li>홀수 길이 hex → BigInteger 파싱이 알아서 처리</li>
     *   <li>클라이언트/프록시가 "00" 을 덧붙여 258자가 된 경우 → 0x00 접두 바이트만 잘라낸다</li>
     *   <li>{@code BigInteger.toByteArray()} 가 붙이는 부호 바이트 0x00 → 제거</li>
     * </ul>
     * 오른쪽(뒤쪽) 패딩은 값을 256배씩 키우므로 절대 하지 않는다.
     */
    static byte[] toFixedBlock(String cipherHex, int k) {
        String s = cipherHex == null ? "" : cipherHex.trim().toLowerCase(Locale.ROOT);
        if (s.isEmpty()) {
            throw new IllegalArgumentException("empty RSA ciphertext");
        }
        if (s.length() > k * 2 + 8) {
            throw new IllegalArgumentException("RSA ciphertext too long: " + s.length() + " hex chars");
        }
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            boolean hex = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f');
            if (!hex) {
                throw new IllegalArgumentException("malformed RSA ciphertext (non-hex character)");
            }
        }

        // radix-16 BigInteger 는 항상 양수로 파싱되므로 부호 비트 문제가 없다.
        BigInteger c = new BigInteger(s, 16);
        byte[] be = c.toByteArray();
        byte[] out = new byte[k];
        if (be.length <= k) {
            System.arraycopy(be, 0, out, k - be.length, be.length);   // 좌측 zero-pad
        } else {
            int off = be.length - k;
            for (int i = 0; i < off; i++) {
                if (be[i] != 0) {
                    throw new IllegalArgumentException("RSA ciphertext exceeds modulus size");
                }
            }
            System.arraycopy(be, off, out, 0, k);                     // 0x00 접두 제거
        }
        return out;
    }

    // ------------------------------------------------------------------ 키 로딩/생성

    private static KeyPair loadOrCreate(Path cachePath) {
        if (cachePath != null) {
            KeyPair cached = tryLoad(cachePath);
            if (cached != null) {
                return cached;
            }
        }
        KeyPair generated = generate();
        if (cachePath != null) {
            tryStore(cachePath, generated);
        }
        return generated;
    }

    private static KeyPair generate() {
        try {
            KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
            // getInstanceStrong() 은 컨테이너에서 엔트로피 고갈로 기동이 멈출 수 있어 쓰지 않는다.
            gen.initialize(new java.security.spec.RSAKeyGenParameterSpec(KEY_BITS, PUBLIC_EXPONENT),
                    new SecureRandom());
            return gen.generateKeyPair();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("failed to generate RSA key pair", e);
        }
    }

    private static KeyPair tryLoad(Path path) {
        try {
            if (!Files.isRegularFile(path)) {
                return null;
            }
            byte[] der = Files.readAllBytes(path);
            KeyFactory kf = KeyFactory.getInstance("RSA");
            PrivateKey priv = kf.generatePrivate(new PKCS8EncodedKeySpec(der));
            if (!(priv instanceof RSAPrivateCrtKey)) {
                log.warn("cached RSA key at {} is not a CRT key; regenerating", path);
                return null;
            }
            RSAPrivateCrtKey crt = (RSAPrivateCrtKey) priv;
            if (crt.getModulus().bitLength() != KEY_BITS
                    || !PUBLIC_EXPONENT.equals(crt.getPublicExponent())) {
                log.warn("cached RSA key at {} has unexpected parameters; regenerating", path);
                return null;
            }
            PublicKey pub = kf.generatePublic(
                    new RSAPublicKeySpec(crt.getModulus(), crt.getPublicExponent()));
            log.info("loaded cached RSA key from {}", path);
            return new KeyPair(pub, priv);
        } catch (IOException | GeneralSecurityException | RuntimeException e) {
            log.warn("cached RSA key at {} unreadable ({}); regenerating", path, e.toString());
            return null;
        }
    }

    private static void tryStore(Path path, KeyPair kp) {
        try {
            Path dir = path.getParent();
            if (dir != null) {
                Files.createDirectories(dir);
            }
            Files.write(path, kp.getPrivate().getEncoded());
            try {
                Set<PosixFilePermission> perms =
                        EnumSet.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE);
                Files.setPosixFilePermissions(path, perms);
            } catch (UnsupportedOperationException | IOException ignored) {
                // 비 POSIX 파일시스템 — 무시
            }
            log.info("generated and cached new RSA key at {}", path);
        } catch (IOException e) {
            // 캐시 실패는 치명적이지 않다 (다음 기동에 새 키가 나올 뿐).
            log.warn("could not cache RSA key at {}: {}", path, e.toString());
        }
    }
}
