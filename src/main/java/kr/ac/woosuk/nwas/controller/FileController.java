package kr.ac.woosuk.nwas.controller;

import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.Part;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import kr.ac.woosuk.nwas.data.FileFixtures;
import kr.ac.woosuk.nwas.nexacro.NexacroColumn;
import kr.ac.woosuk.nwas.nexacro.NexacroDataset;
import kr.ac.woosuk.nwas.nexacro.NexacroResponse;
import kr.ac.woosuk.nwas.nexacro.NexacroXmlWriter;

/**
 * 파일 업로드 · 다운로드 · 삭제 · 인라인 뷰 계열.
 *
 * <pre>
 *   GET  /File/downloadFile.do?storgeCd&uploadId&uploadSeq     ExtFileDownload(XHR blob)
 *   POST /File/deleteFile.do                                   ComService 트랜잭션
 *   POST /WsFile/uploadWsFile.do?propCd&fileName               ExtFileUpload(multipart XHR)
 *   GET  /WsFile/downloadFile.do?propCd&fileName&orgName       ExtFileDownload(XHR blob)
 *   POST /WsFile/deleteWsFile.do                               ComService 트랜잭션
 *   GET  /WsFile/imageView.do?propCd&fileName                  &lt;img&gt; / set_image
 *   GET  /WsFile/pdfView.do?propCd&fileName                    Previewer iframe
 * </pre>
 *
 * <h3>실제 저장은 하지 않는다</h3>
 * 업로드는 메모리에 잠깐만 두고(스텁) 파일 ID 를 돌려주며, 다운로드는 요청 파일명의 확장자만 보고
 * {@link FileFixtures} 가 즉석에서 만든 합성 바이트를 내려준다.
 * 클라이언트 계약상 이걸로 충분하다:
 * <ul>
 *   <li>업로드({@code gfn_uploadWsFile})는 <b>응답 본문을 한 글자도 읽지 않는다</b>.
 *       원본명/저장명(UUID)을 클라이언트가 이미 만들어 들고 있고, onsuccess 콜백은 자기 로컬 값만 쓴다.
 *       HTTP 200 + <b>비어있지 않은</b> Nexacro XML 이면 성공, 본문이 비면 errorcode 9901 로 실패한다.</li>
 *   <li>다운로드({@code nexacro.ExtFileDownload})는 {@code responseType="blob"} GET 이고
 *       저장 파일명은 호출자가 넘긴 인자로 정해진다 — <b>서버의 Content-Disposition 은 무시된다.</b>
 *       그래도 브라우저로 직접 열었을 때를 위해 RFC 5987 로 올바르게 붙여 둔다.</li>
 * </ul>
 *
 * <h3>새 취약점을 심지 않기 위한 방침</h3>
 * {@code propCd} / {@code storgeCd} / {@code fileName} 은 원본에서도 검증되지 않는 클라이언트 문자열이다.
 * 이 값을 파일시스템 경로에 이어붙이면 <b>원본에 없던 경로 탈출</b>을 새로 심는 것이므로,
 * 여기서는 어떤 경로 해석에도 쓰지 않고 확장자 판정과 로깅에만 사용한다
 * (WebMvcConfig 의 SandboxedPathResourceResolver 와 같은 방침).
 */
@Controller
public class FileController {

    private static final Logger log = LoggerFactory.getLogger(FileController.class);

    /** 업로드 스텁 보관 한도. 초과하면 가장 오래된 것부터 버린다. */
    private static final int UPLOAD_STORE_CAPACITY = 64;

    private final FileFixtures files;
    private final UploadStore uploads = new UploadStore(UPLOAD_STORE_CAPACITY);

    public FileController(FileFixtures files) {
        this.files = files;
    }

    // =================================================================== File/ 계열

    /**
     * 구(舊) 저장소 다운로드. {@code gfn_downloadFile({storgeCd, uploadId, uploadSeq, ...})} 전용.
     *
     * <p>수집된 65개 화면 중 이 함수를 쓰는 곳은 없다(comFile.xjs.js 라이브러리 전용 경로).
     * 세 파라미터 중 하나라도 비면 클라이언트가 요청 자체를 만들지 않으므로 서버는 관대하게 받는다.
     */
    @GetMapping("/File/downloadFile.do")
    @ResponseBody
    public ResponseEntity<byte[]> downloadFile(
            @RequestParam(name = "storgeCd", required = false, defaultValue = "") String storgeCd,
            @RequestParam(name = "uploadId", required = false, defaultValue = "") String uploadId,
            @RequestParam(name = "uploadSeq", required = false, defaultValue = "0") String uploadSeq,
            HttpServletRequest request) {

        if (!LoginController.isLoggedIn(request)) {
            // ExtFileDownload 의 onerror 핸들러는 컴포넌트를 destroy 만 한다 → 조용한 실패.
            // 오류 페이지 HTML 을 blob 으로 저장시키지 않으려고 본문을 비운다.
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new byte[0]);
        }

        // 저장명이 없으므로 uploadId 를 파일명처럼 취급한다(확장자 판정용일 뿐 경로로 쓰지 않는다).
        String name = uploadId.isEmpty() ? "attachment.txt" : uploadId;
        log.debug("파일 다운로드(File): storgeCd={} uploadId={} uploadSeq={}",
                storgeCd, uploadId, uploadSeq);
        byte[] body = FileFixtures.placeholderFor(name);
        return binary(body, FileFixtures.contentTypeFor(name), name, true);
    }

    /**
     * 구 저장소 파일 삭제.
     *
     * <p>args: {@code storgeCd='X'} {@code uploadId='Y'} {@code uploadSeq=0}
     * ({@code uploadSeq} 만 따옴표 없이 붙는다 — comFile.xjs.js 원본 그대로).
     * outds 가 없으므로 {@code ErrorCode=0} 만 있으면 된다.
     */
    @PostMapping("/File/deleteFile.do")
    @ResponseBody
    public ResponseEntity<String> deleteFile(HttpServletRequest request) {
        Map<String, String> args = MainController.args(request);
        if (!LoginController.isLoggedIn(request)) {
            return NexacroXmlWriter.toEntity(NexacroResponse.sessionExpired(null));
        }
        // 실제 저장소가 없으므로 기록만 남긴다.
        log.debug("파일 삭제(File): storgeCd={} uploadId={} uploadSeq={}",
                args.get("storgeCd"), args.get("uploadId"), args.get("uploadSeq"));
        return NexacroXmlWriter.toEntity(NexacroResponse.ok());
    }

    // =================================================================== WsFile/ 계열

    /**
     * 업로드 스텁. {@code nexacro.ExtFileUpload} 가 doAction 을 타지 않고 직접 XHR POST 한다.
     *
     * <pre>
     *   POST /WsFile/uploadWsFile.do?propCd={propCd}&amp;fileName={uuid}.{ext}
     *   Content-Type: multipart/form-data
     *     · 파일 파트의 <b>필드명이 파일명 그 자체</b>다 (고정 "file" 이 아니다).
     *     · 텍스트 파트 inputDatasets 는 gfn_uploadWsFile 경로에서는 보통 빈 문자열.
     * </pre>
     *
     * <p>바이트는 메모리에 잠깐만 두고(용량 한도 초과 시 오래된 것부터 폐기) 파일 ID 를 만들어
     * {@code ds_upload} 로 돌려준다. 원본 클라이언트는 이 응답을 읽지 않지만, 디버깅과
     * 다른 도구에서의 확인을 위해 실어 둔다(응답 Dataset 이 남아도 클라이언트는 그냥 무시한다).
     */
    @PostMapping("/WsFile/uploadWsFile.do")
    @ResponseBody
    public ResponseEntity<String> uploadWsFile(
            @RequestParam(name = "propCd", required = false, defaultValue = "") String propCd,
            @RequestParam(name = "fileName", required = false, defaultValue = "") String fileName,
            HttpServletRequest request) {

        if (!LoginController.isLoggedIn(request)) {
            return NexacroXmlWriter.toEntity(NexacroResponse.sessionExpired(null));
        }

        String ext = FileFixtures.extensionOf(fileName);
        if (!FileFixtures.UPLOAD_ALLOWED_EXTENSIONS.contains(ext)) {
            // 클라이언트(gfn_uploadWsFile)도 jpg/jpeg/gif/png/bmp 만 통과시킨다. 서버도 같은 검증을 한다.
            return NexacroXmlWriter.toEntity(NexacroResponse.error(
                    NexacroResponse.ERROR_PROTOCOL, "허용되지 않은 파일 형식입니다."));
        }

        long received = 0;
        String partName = "";
        try {
            for (Part part : request.getParts()) {
                // 파일 파트는 필드명이 파일명 그 자체다 → 이름이 아니라 submittedFileName 으로 가린다.
                if (part.getSubmittedFileName() == null) {
                    continue;   // inputDatasets 등 텍스트 파트
                }
                received += part.getSize();
                if (partName.isEmpty()) {
                    partName = part.getName();
                }
            }
        } catch (IOException | ServletException | IllegalStateException e) {
            // 파트가 없거나(빈 업로드) 한도를 넘긴 경우. 원본도 여기서 실패를 알리지 않는다.
            log.debug("업로드 파트 파싱 실패: {}", e.getMessage());
        }

        String fileId = uploads.put(propCd, fileName, received);
        log.debug("업로드 스텁: propCd={} fileName={} partName={} bytes={} fileId={}",
                propCd, fileName, partName, received, fileId);

        Map<String, Object> row = new LinkedHashMap<>();
        row.put("propCd", propCd);
        row.put("fileName", fileName);
        row.put("fileId", fileId);
        row.put("fileSize", String.valueOf(received));

        return NexacroXmlWriter.toEntity(NexacroResponse.ok().add(
                new NexacroDataset("ds_upload", UPLOAD_RESULT_COLUMNS).addRow(row)));
    }

    /** 업로드 스텁이 돌려주는 결과 데이터셋 스키마(원본 클라이언트는 읽지 않는다 — 디버깅용). */
    private static final List<NexacroColumn> UPLOAD_RESULT_COLUMNS = Arrays.asList(
            new NexacroColumn("propCd", "STRING", 32),
            new NexacroColumn("fileName", "STRING", 256),
            new NexacroColumn("fileId", "STRING", 64),
            new NexacroColumn("fileSize", "BIGDECIMAL", 16));

    /**
     * WsFile 다운로드. 실사용 경로다(수집 화면에서 {@code gfn_downloadWsFile} 7건).
     *
     * <p>저장 파일명은 클라이언트가 {@code orgName} 으로 정하므로 서버 헤더의 파일명은 실제로는
     * 쓰이지 않는다. 그래도 한글 파일명을 RFC 5987({@code filename*=UTF-8''...})로 정확히 붙인다.
     */
    @GetMapping("/WsFile/downloadFile.do")
    @ResponseBody
    public ResponseEntity<byte[]> downloadWsFile(
            @RequestParam(name = "propCd", required = false, defaultValue = "") String propCd,
            @RequestParam(name = "fileName", required = false, defaultValue = "") String fileName,
            @RequestParam(name = "orgName", required = false, defaultValue = "") String orgName,
            HttpServletRequest request) {

        if (!LoginController.isLoggedIn(request)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new byte[0]);
        }

        // 확장자 판정은 원본명 우선(저장명은 UUID.ext 라 보통 같다). 경로로는 쓰지 않는다.
        String display = orgName.isEmpty() ? fileName : orgName;
        if (display.isEmpty()) {
            // 파라미터가 비어 있으면 해당 저장소의 합성 첨부 1건을 대신 내려준다.
            display = firstAttachmentName(propCd);
        }
        log.debug("파일 다운로드(WsFile): propCd={} fileName={} orgName={}", propCd, fileName, orgName);
        byte[] body = FileFixtures.placeholderFor(display);
        return binary(body, FileFixtures.contentTypeFor(display), display, true);
    }

    /**
     * WsFile 삭제.
     *
     * <p>args 는 {@code propCd='X'} {@code fileName='<enc>'} {@code orgName=<enc>} 로 온다 —
     * CTF: 원본 동작 그대로 ({@code orgName} 만 따옴표가 빠져 있는 comWsFile.xjs.js 의 결함).
     * 값은 {@code encodeURIComponent} 되어 있으므로 서버에서 한 번 더 디코드해야 원문이 된다.
     */
    @PostMapping("/WsFile/deleteWsFile.do")
    @ResponseBody
    public ResponseEntity<String> deleteWsFile(HttpServletRequest request) {
        Map<String, String> args = MainController.args(request);
        if (!LoginController.isLoggedIn(request)) {
            return NexacroXmlWriter.toEntity(NexacroResponse.sessionExpired(null));
        }
        String propCd = args.getOrDefault("propCd", "");
        String fileName = decodeUri(args.getOrDefault("fileName", ""));
        String orgName = decodeUri(args.getOrDefault("orgName", ""));
        uploads.remove(propCd, fileName);
        log.debug("파일 삭제(WsFile): propCd={} fileName={} orgName={}", propCd, fileName, orgName);
        return NexacroXmlWriter.toEntity(NexacroResponse.ok());
    }

    /**
     * 이미지 인라인 뷰.
     *
     * <p>{@code gfn_wsImageView} 는 {@code comp.set_image("URL('...')")} 를 호출한다 — XHR 이 아니라
     * 브라우저의 일반 이미지 로드이므로 <b>실제 image/* Content-Type 이 필요</b>하고
     * {@code Content-Disposition} 은 inline 이어야 한다.
     *
     * <p>참고(원본 결함): {@code gfn_getWsPreviewUrl} 은 확장자가 이미지/pdf 가 아니면
     * <b>쿼리스트링 없는 맨 {@code WsFile/imageView.do}</b> 를 돌려준다 → 여기로 파라미터 없이 들어온다.
     * 그래도 200 + 자리표시자 이미지를 내려주면 화면이 깨지지 않는다.
     */
    @GetMapping("/WsFile/imageView.do")
    @ResponseBody
    public ResponseEntity<byte[]> imageView(
            @RequestParam(name = "propCd", required = false, defaultValue = "") String propCd,
            @RequestParam(name = "fileName", required = false, defaultValue = "") String fileName,
            HttpServletRequest request) {

        if (!LoginController.isLoggedIn(request)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new byte[0]);
        }
        log.debug("이미지 뷰: propCd={} fileName={}", propCd, fileName);
        byte[] png = FileFixtures.placeholderPng();
        return binary(png, "image/png",
                fileName.isEmpty() ? "preview.png" : fileName, false);
    }

    /** PDF 인라인 뷰. Previewer iframe 이 여는 경로이므로 application/pdf + inline. */
    @GetMapping("/WsFile/pdfView.do")
    @ResponseBody
    public ResponseEntity<byte[]> pdfView(
            @RequestParam(name = "propCd", required = false, defaultValue = "") String propCd,
            @RequestParam(name = "fileName", required = false, defaultValue = "") String fileName,
            HttpServletRequest request) {

        if (!LoginController.isLoggedIn(request)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new byte[0]);
        }
        log.debug("PDF 뷰: propCd={} fileName={}", propCd, fileName);
        byte[] pdf = FileFixtures.placeholderPdf();
        return binary(pdf, "application/pdf",
                fileName.isEmpty() ? "preview.pdf" : fileName, false);
    }

    // =================================================================== 공용 헬퍼

    /** 저장소의 합성 첨부 목록 중 첫 항목의 원본명. 목록이 비면 기본 텍스트 파일명. */
    private String firstAttachmentName(String propCd) {
        for (Map<String, Object> row : files.attachments(propCd)) {
            Object org = row.get("orgName");
            if (org != null && !String.valueOf(org).isEmpty()) {
                return String.valueOf(org);
            }
        }
        return "attachment.txt";
    }

    /**
     * 바이너리 응답 1건.
     *
     * @param attachment true 면 {@code attachment}, false 면 {@code inline}.
     */
    static ResponseEntity<byte[]> binary(byte[] body, String contentType,
                                         String fileName, boolean attachment) {
        clearResponseCharset();
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(contentType));
        headers.setContentLength(body.length);
        headers.set(HttpHeaders.CONTENT_DISPOSITION,
                contentDisposition(attachment ? "attachment" : "inline", fileName));
        headers.setCacheControl("no-store, no-cache, must-revalidate");
        headers.setPragma("no-cache");
        // 브라우저가 파일 내용을 스니핑해 다른 타입으로 해석하지 못하게 한다(우리 쪽 기본 안전장치).
        headers.set("X-Content-Type-Options", "nosniff");
        return new ResponseEntity<>(body, headers, HttpStatus.OK);
    }

    /**
     * 바이너리 응답에 {@code charset=UTF-8} 이 따라붙는 것을 막는다.
     *
     * <p>{@code application.yml} 의 {@code server.servlet.encoding.force=true} 때문에
     * {@code CharacterEncodingFilter} 가 모든 응답에 UTF-8 을 강제로 걸어 두고, Tomcat 은
     * 나중에 지정한 Content-Type 뒤에 그 charset 을 이어붙인다. {@code image/png;charset=UTF-8}
     * 같은 값은 잘못된 표기이므로 헤더를 쓰기 직전에 인코딩 설정을 해제한다.
     * (설정 파일은 담당 파일이 아니라 여기서 요청 단위로만 되돌린다)
     */
    private static void clearResponseCharset() {
        org.springframework.web.context.request.RequestAttributes attrs =
                org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
        if (!(attrs instanceof org.springframework.web.context.request.ServletRequestAttributes)) {
            return;
        }
        javax.servlet.http.HttpServletResponse response =
                ((org.springframework.web.context.request.ServletRequestAttributes) attrs).getResponse();
        if (response == null || response.isCommitted()) {
            return;
        }
        try {
            response.setCharacterEncoding(null);
        } catch (RuntimeException ignore) {
            // 이 동작을 지원하지 않는 컨테이너면 charset 파라미터가 남을 뿐 기능에는 영향이 없다.
        }
    }

    /**
     * RFC 5987 파일명 인코딩.
     *
     * <p>{@code filename="..."} 에는 ASCII 로 안전하게 낮춘 이름을, {@code filename*=UTF-8''...} 에는
     * 퍼센트 인코딩한 원문을 싣는다. 한글 파일명이 이 조합에서만 모든 브라우저에서 제대로 뜬다.
     * 파일명에 들어간 개행/따옴표/경로 구분자는 헤더 인젝션 방지를 위해 먼저 제거한다.
     */
    static String contentDisposition(String type, String rawFileName) {
        String safe = sanitizeFileName(rawFileName);
        String ascii = toAsciiFallback(safe);
        StringBuilder sb = new StringBuilder(64);
        sb.append(type).append("; filename=\"").append(ascii).append('"');
        sb.append("; filename*=UTF-8''").append(percentEncode(safe));
        return sb.toString();
    }

    /** CR/LF·따옴표·경로 구분자 제거. 파일시스템 접근에는 쓰지 않지만 헤더 안전을 위해 정리한다. */
    private static String sanitizeFileName(String name) {
        if (name == null || name.trim().isEmpty()) {
            return "download";
        }
        StringBuilder sb = new StringBuilder(name.length());
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (c == '\r' || c == '\n' || c == '"' || c == '\\' || c == '/' || c < 0x20) {
                continue;
            }
            sb.append(c);
        }
        String out = sb.toString().trim();
        return out.isEmpty() ? "download" : out;
    }

    /** 비 ASCII 문자를 '_' 로 바꾼 폴백 이름. */
    private static String toAsciiFallback(String name) {
        StringBuilder sb = new StringBuilder(name.length());
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            sb.append((c >= 0x20 && c < 0x7F) ? c : '_');
        }
        String out = sb.toString();
        return out.isEmpty() ? "download" : out;
    }

    /** RFC 5987 의 attr-char 만 남기고 나머지를 %XX 로. */
    private static String percentEncode(String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        StringBuilder sb = new StringBuilder(bytes.length * 3);
        for (byte b : bytes) {
            int v = b & 0xFF;
            boolean unreserved =
                    (v >= 'A' && v <= 'Z') || (v >= 'a' && v <= 'z') || (v >= '0' && v <= '9')
                            || v == '!' || v == '#' || v == '$' || v == '&' || v == '+' || v == '-'
                            || v == '.' || v == '^' || v == '_' || v == '`' || v == '|' || v == '~';
            if (unreserved) {
                sb.append((char) v);
            } else {
                sb.append('%').append(String.format(Locale.ROOT, "%02X", v));
            }
        }
        return sb.toString();
    }

    /** comWsFile 이 args 값에 걸어 둔 {@code encodeURIComponent} 를 되돌린다. */
    private static String decodeUri(String v) {
        if (v == null || v.indexOf('%') < 0) {
            return v;
        }
        try {
            // '+' 는 encodeURIComponent 결과에 나오지 않으므로 진짜 '+' 다. 먼저 가려 둔다.
            String guarded = v.replace("+", "%2B");
            return decodeUtf8(guarded);
        } catch (RuntimeException e) {
            return v;
        }
    }

    private static String decodeUtf8(String v) {
        try {
            return java.net.URLDecoder.decode(v, StandardCharsets.UTF_8.name());
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    // =================================================================== 업로드 스텁 저장소

    /**
     * 업로드 메타데이터 전용 인메모리 스텁.
     *
     * <p>바이트 자체는 보관하지 않는다(대용량을 힙에 쌓을 이유가 없다). 원본 클라이언트가
     * 업로드 응답을 읽지 않으므로 여기 담긴 값은 로그/디버깅용이다.
     * 한도를 넘으면 가장 오래된 항목부터 버린다.
     */
    static final class UploadStore {

        private final int capacity;
        private final LinkedHashMap<String, Entry> entries;

        UploadStore(int capacity) {
            this.capacity = Math.max(1, capacity);
            this.entries = new LinkedHashMap<String, Entry>(16, 0.75f, false) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Entry> eldest) {
                    return size() > UploadStore.this.capacity;
                }
            };
        }

        synchronized String put(String propCd, String fileName, long size) {
            String key = key(propCd, fileName);
            String fileId = Long.toHexString(System.nanoTime()) + Integer.toHexString(key.hashCode());
            entries.put(key, new Entry(fileId, propCd, fileName, size, System.currentTimeMillis()));
            return fileId;
        }

        synchronized void remove(String propCd, String fileName) {
            entries.remove(key(propCd, fileName));
        }

        synchronized int size() {
            return entries.size();
        }

        private static String key(String propCd, String fileName) {
            return (propCd == null ? "" : propCd) + "\u0000" + (fileName == null ? "" : fileName);
        }

        static final class Entry {
            final String fileId;
            final String propCd;
            final String fileName;
            final long size;
            final long createdAt;

            Entry(String fileId, String propCd, String fileName, long size, long createdAt) {
                this.fileId = fileId;
                this.propCd = propCd;
                this.fileName = fileName;
                this.size = size;
                this.createdAt = createdAt;
            }
        }
    }
}
