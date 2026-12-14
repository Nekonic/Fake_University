package kr.ac.woosuk.nwas.controller;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;
import javax.servlet.http.Part;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import kr.ac.woosuk.nwas.config.NwasProperties;
import kr.ac.woosuk.nwas.data.FixtureRepository;
import kr.ac.woosuk.nwas.nexacro.NexacroColumn;
import kr.ac.woosuk.nwas.nexacro.NexacroDataset;
import kr.ac.woosuk.nwas.nexacro.NexacroResponse;
import kr.ac.woosuk.nwas.nexacro.NexacroXmlReader;
import kr.ac.woosuk.nwas.nexacro.NexacroXmlWriter;

/**
 * 리포트 · 미리보기 · 에디터 호스트 페이지, 엑셀 익스포트/임포트, 메시징, 그리고
 * 파일 첨부를 동반하는 업무 저장 엔드포인트 묶음.
 *
 * <p>응답 타입이 세 갈래로 갈린다(분석 3절):
 * <ol>
 *   <li><b>Nexacro Dataset XML</b> — selectReport / 메시징 3종 / 업무 save·delete / 엑셀 1단계</li>
 *   <li><b>HTML 페이지</b> — rd/openReport.do, previewer.do, wysiwyg.do, module/index.do</li>
 *   <li><b>바이너리</b> — 엑셀 2단계({@code .xlsx})</li>
 * </ol>
 *
 * <p><b>실제 발송·저장은 하지 않는다.</b> 메일/SMS/카카오는 요청만 로그로 남기고 성공을 돌려주며,
 * 업무 save/delete 는 픽스처를 바꾸지 않는다. 원본 클라이언트가 요구하는 최소 계약이 그것뿐이다.
 */
@Controller
public class ReportController {

    private static final Logger log = LoggerFactory.getLogger(ReportController.class);

    private final NwasProperties props;
    private final ExportStore exports = new ExportStore(32);

    public ReportController(NwasProperties props) {
        this.props = props;
    }

    // =============================================================================
    // 1. iframe 호스트 페이지 (HTML)
    // =============================================================================

    /**
     * {@code nexacro.RdReport} 의 iframe src.
     *
     * <p><b>프린트 버튼과 무관하게 12개 화면이 폼 로드 즉시 요청한다</b> —
     * {@code new RdReport("rpt", ...)} 를 폼 정의에 박아 둔 화면들(extAkcStndtScrePrt,
     * extAdrPaymentCert, extCgdSRecScore, extCcrCScheduleForStud …)이 그렇다.
     * 404 를 내면 그 화면들 안에 오류 페이지가 박혀 보인다.
     *
     * <p>계약: 전역 {@code window.fn_openReport(params)} 하나. RdReport 는 {@code _isReady} 를
     * 검사하지 않으므로 onReady 통지는 선택이지만, 통지해 두면 {@code onready} 이벤트를 쓰는 화면도
     * 정상 동작한다. {@code gfn_resetReportForm} 이 {@code openReport(false)} 를 호출하므로
     * <b>불리언 인자도 견뎌야 한다.</b>
     *
     * <p>m-Report 서브시스템(.mrd 렌더러)은 상용이라 재현 대상이 아니다. 여기서는 넘겨받은
     * 파라미터를 그대로 보여주는 자리표시자를 그린다.
     */
    @GetMapping("/rd/openReport.do")
    @ResponseBody
    public ResponseEntity<String> openReport() {
        return html(reportHostPage());
    }

    /**
     * 미리보기 호스트.
     *
     * <p>두 가지 방식으로 열린다:
     * <ul>
     *   <li>{@code nexacro.Previewer} 컴포넌트의 iframe src (쿼리스트링 없음)
     *       → 전역 {@code window.fn_openViewer({previewType, previewUrl})} 를 기다린다.
     *       {@code gfn_resetPreviewer} 가 {@code openViewer({})} 를 보내므로 빈 객체도 견뎌야 한다.</li>
     *   <li>{@code gfn_previewerNewPopup} 의 {@code window.open(...?previewType=&previewUrl=)}
     *       → 쿼리스트링만으로 즉시 렌더한다.</li>
     * </ul>
     */
    @GetMapping("/previewer.do")
    @ResponseBody
    public ResponseEntity<String> previewer(
            @RequestParam(name = "previewType", required = false, defaultValue = "") String previewType,
            @RequestParam(name = "previewUrl", required = false, defaultValue = "") String previewUrl) {
        return html(previewerHostPage(previewType, previewUrl));
    }

    /**
     * WYSIWYG 에디터 호스트.
     *
     * <p><b>여기만 onReady 통지가 필수다.</b> {@code Wysiwyg._onWebLoad} 는 wait cursor 를 켠 채
     * {@code loadEditer} 를 호출하고, {@code _isReady} 는 페이지가 onReady 를 통지해야만 true 가 된다.
     * false 로 남으면 {@code readEditContent()} 가 즉시 return 해서 <b>입력 내용이 데이터셋에
     * 절대 반영되지 않고</b> 대기 커서도 풀리지 않는다.
     *
     * <p>페이지가 정의해야 하는 전역: {@code loadEditer}, {@code setEditData(value, isNull)},
     * {@code getEditData()}, {@code setReadOnly(bool)}, {@code setOption(jsonString)}.
     *
     * <p>수집된 65개 화면 중 Wysiwyg 를 만드는 곳은 0건이라 현재는 호출되지 않는다.
     */
    @GetMapping("/wysiwyg.do")
    @ResponseBody
    public ResponseEntity<String> wysiwyg() {
        return html(wysiwygHostPage());
    }

    /**
     * MDI 탭 우클릭 "새창으로 열기" 가 {@code window.open} 으로 여는 HTML 셸.
     *
     * <p>다중창 차단 쿠키는 {@code path=/main/index.do} 로 스코프되어 있어 이 경로는 걸리지 않는다.
     *
     * <p>원본은 ModuleFrame 계열 xadl 로 부팅하는 것으로 보이나 그 xadl 도
     * {@code /ui/ModuleFrame/WorkFrame.xfdl.js} 도 수집되지 않았다. 여기서는 기존 셸(shell.jsp)을
     * 그대로 재사용하고 {@code gv_initMenuSeq} 에 menuSeq 를 넣어 딥링크만 맞춘다 —
     * <b>원본과 프레임 구성이 다르다</b>(좌측 메뉴/탑프레임이 그대로 붙는다).
     */
    @GetMapping("/module/index.do")
    public String moduleIndex(HttpServletRequest request,
                              @RequestParam(name = "menuSeq", required = false) String menuSeq,
                              @RequestParam(name = "param", required = false) String param,
                              Model model) {
        if (!LoginController.isLoggedIn(request)) {
            return "redirect:/login.do?userDivRcd=";
        }
        HttpSession session = request.getSession(false);
        model.addAttribute("siteTitle", props.getSiteTitle());
        model.addAttribute("operEnv", props.getOperEnv());
        model.addAttribute("uiPath", props.getUiPath());
        model.addAttribute("language", attr(session, LoginController.SESSION_LANGUAGE, props.getLanguage()));
        model.addAttribute("appUrl", props.getAppUrl());
        model.addAttribute("reportUrl", props.getReportUrl());
        model.addAttribute("hasUserSession", "true");
        model.addAttribute("userDivRcd",
                attr(session, LoginController.SESSION_USER_DIV_RCD, props.getUserDivRcd()));
        model.addAttribute("checkSugangNetfunnel", String.valueOf(props.isCheckSugangNetfunnel()));
        model.addAttribute("initMenuSeq", menuSeq == null ? "" : menuSeq);
        model.addAttribute("initParam", param == null ? "" : param);
        model.addAttribute("resourceVersion", String.valueOf(System.currentTimeMillis()));
        return "shell";
    }

    private static String attr(HttpSession session, String key, String fallback) {
        Object v = (session == null) ? null : session.getAttribute(key);
        return (v == null || String.valueOf(v).isEmpty()) ? fallback : String.valueOf(v);
    }

    // =============================================================================
    // 2. 리포트 정의 조회
    // =============================================================================

    /**
     * 리포트 ID → 리포트 정의(제목 + .mrd 경로).
     *
     * <p>{@code gfn_reportPopup} / {@code gfn_reportForm} 은 {@code mrdFile} 에 {@code .mrd} 가
     * <b>없을 때만</b> 이 엔드포인트를 부른다. 수집된 화면의 mrdFile 20종은 전부 {@code .mrd} 로
     * 끝나므로 실제로는 호출되지 않는 죽은 경로다.
     *
     * <p>{@code ds_report.rowcount == 0} 이면 클라이언트가 "리포트가 존재하지 않습니다." 를 띄운다.
     * 여기서는 요청한 reportId 를 그대로 .mrd 경로로 만들어 1행을 돌려준다.
     */
    @PostMapping("/ComReport/selectReport.do")
    @ResponseBody
    public ResponseEntity<String> selectReport(HttpServletRequest request) {
        Map<String, String> args = MainController.args(request);
        if (!LoginController.isLoggedIn(request)) {
            return NexacroXmlWriter.toEntity(NexacroResponse.sessionExpired(null));
        }
        String reportId = args.getOrDefault("reportId", "").trim();
        if (reportId.isEmpty()) {
            // 0행 → 클라이언트가 "리포트가 존재하지 않습니다." 알림.
            return NexacroXmlWriter.toEntity(NexacroResponse.ok()
                    .add(NexacroDataset.empty("ds_report", REPORT_COLUMNS)));
        }
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("printNm", reportId);
        row.put("url", reportId.endsWith(".mrd") ? reportId : "/" + reportId + ".mrd");
        return NexacroXmlWriter.toEntity(NexacroResponse.ok()
                .add(new NexacroDataset("ds_report", REPORT_COLUMNS).addRow(row)));
    }

    /** ds_report — 클라이언트가 읽는 컬럼은 printNm(팝업 제목)과 url(.mrd 경로) 둘뿐이다. */
    private static final List<NexacroColumn> REPORT_COLUMNS = Arrays.asList(
            new NexacroColumn("printNm", "STRING", 256),
            new NexacroColumn("url", "STRING", 256));

    // =============================================================================
    // 3. 엑셀 익스포트 / 임포트
    // =============================================================================

    /**
     * 그리드 엑셀 내보내기 <b>1단계</b>(그리고 임포트 진입점).
     *
     * <pre>
     *   요청 in : &lt;Dataset id="COMMAND"&gt; &lt;Dataset id="STYLE"&gt; &lt;Dataset id="CELL"&gt;
     *             (클라이언트 inDatasets 문자열 "COMMAND=_ds_command STYLE=_ds_style2 CELL=_ds_cell"
     *              의 <b>좌변</b>이 와이어 이름이다)
     *   응답 out: &lt;Dataset id="RESPONSE"&gt; 0행에 instanceid / url
     * </pre>
     *
     * <p>COMMAND 0행의 주요 컬럼: command(=export) · item(그리드 id) · seq · startrow · eof ·
     * instanceid · url · range("sheet1!A1") · exporthead · exportfilename · format(머리글 XML).
     * CELL 은 컬럼 {@code Column0..ColumnN}, 1행 = 그리드 1행이며 값은
     * {@code 표시문자열 + U+001D + 스타일인덱스} 형태라 앞부분만 쓴다.
     *
     * <p>{@code transferrowcount=0} 이라 그리드 1개당 POST 1회로 끝난다. 그리드 배열이면 N회 오고
     * 매 회 이전 응답의 instanceid/url 이 다시 실려오므로 <b>서버가 한 워크북에 누적</b>해야 한다.
     *
     * <p><b>url 은 반드시 {@code .xlsx} 로 끝나고 쿼리스트링이 없어야 한다.</b>
     * {@code nexacro._downloadExport} 가 확장자로 분기해 숨은 폼 POST 다운로드 경로를 타는데,
     * 확장자 판정이 깨지면 {@code window.open} 팝업(차단 위험) 경로로 샌다.
     *
     * <p>{@code /nxCheckExport.do} 는 체크된 행만 보내는 것뿐이고 프로토콜이 완전히 동일하다.
     * {@code /XExportImport.do} 는 IjectJS 의 구형 경로로 STYLE 데이터셋 이름만 다르고 역시 동일하다.
     */
    @PostMapping({"/nxExportImport.do", "/nxCheckExport.do", "/XExportImport.do"})
    @ResponseBody
    public ResponseEntity<String> nxExportImport(HttpServletRequest request) {
        String contentType = request.getContentType();
        if (contentType != null && contentType.toLowerCase(Locale.ROOT).startsWith("multipart/")) {
            return excelImport(request);
        }
        return excelExport(request);
    }

    private ResponseEntity<String> excelExport(HttpServletRequest request) {
        if (!LoginController.isLoggedIn(request)) {
            return NexacroXmlWriter.toEntity(NexacroResponse.sessionExpired(null));
        }

        String body = MainController.readBody(request);
        // 엑셀 익스포트만 commdataformat 을 명시적으로 넘기고, 그 값이 2 = SSV 다
        // (CompBase.js `_pTransactionItem._serializeData`: 1=BIN 2=SSV 3=JSON 그 외=XML).
        // 그래서 이 엔드포인트의 요청 본문은 XML 이 아니라 "SSV:utf-8" 로 시작하는 SSV 스트림이다.
        // 응답은 반대로 항상 XML 로 내려도 된다 — 클라이언트 `_deserializeData` 가 앞 3글자로
        // SSV/CSV/PPX/JSON/XML 을 자동 판별한다.
        Map<String, List<Map<String, String>>> in;
        if (SsvReader.looksLikeSsv(body)) {
            in = SsvReader.read(body);
        } else {
            try {
                // 혹시 XML 로 오는 배포본을 대비한 폴백. CELL 값에는 원본이 이스케이프하지 않는
                // 제어문자(U+001D)가 섞여 있어 XML 파서가 거부하므로 먼저 걸러낸다.
                in = NexacroXmlReader.read(sanitizeXmlControlChars(body));
            } catch (IllegalArgumentException e) {
                return NexacroXmlWriter.toEntity(
                        NexacroResponse.error(NexacroResponse.ERROR_PROTOCOL, e.getMessage()));
            }
        }

        Map<String, String> command = NexacroXmlReader.firstRow(in, "COMMAND");
        if (command.isEmpty()) {
            return NexacroXmlWriter.toEntity(NexacroResponse.missingDataset("COMMAND"));
        }

        String instanceId = sanitizeInstanceId(command.get("instanceid"));
        ExportStore.Job job = exports.open(instanceId, command.get("exportfilename"));

        String sheetName = sheetNameOf(command.get("range"), command.get("item"));
        ExportStore.Sheet sheet = job.sheet(sheetName);

        // 머리글은 첫 파티션(startrow==0)에서만 붙인다. exporthead 에 "nohead" 가 있으면 생략.
        String exportHead = nvl(command.get("exporthead"));
        boolean firstPartition = "0".equals(nvl(command.get("startrow")).trim())
                || nvl(command.get("startrow")).trim().isEmpty();
        if (firstPartition && sheet.header.isEmpty() && !exportHead.contains("nohead")) {
            sheet.header.addAll(parseHeadRows(command.get("format")));
        }

        List<Map<String, String>> cells = in.get("CELL");
        if (cells != null) {
            for (Map<String, String> row : cells) {
                sheet.rows.add(toCellRow(row));
            }
        }

        String url = absoluteUrl(request, "/nxExportFile/" + job.id + ".xlsx");
        log.debug("엑셀 익스포트: instance={} sheet={} rows={} eof={} url={}",
                job.id, sheetName, sheet.rows.size(), command.get("eof"), url);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("instanceid", job.id);
        response.put("url", url);
        return NexacroXmlWriter.toEntity(NexacroResponse.ok()
                .add(new NexacroDataset("RESPONSE", EXPORT_RESPONSE_COLUMNS).addRow(response)));
    }

    /**
     * 엑셀 가져오기(숨은 폼 multipart POST).
     *
     * <p>필드: 파일 input {@code upfile}, 히든 input {@code ds_command}(COMMAND 데이터셋 직렬화).
     *
     * <p>실제 xlsx 파싱은 하지 않는다 — Apache POI 같은 의존성을 pom.xml 에 추가할 수 없고,
     * 이 복제본에서 시트 내용을 되돌려 줄 필요도 없기 때문이다. {@code ErrorCode=0} 과
     * 빈 {@code outDs} · {@code IMPORTFILES} 를 돌려주면 화면은 "가져온 자료 없음" 상태로 정상 진행한다.
     */
    private ResponseEntity<String> excelImport(HttpServletRequest request) {
        if (!LoginController.isLoggedIn(request)) {
            return NexacroXmlWriter.toEntity(NexacroResponse.sessionExpired(null));
        }
        String uploaded = "";
        long size = 0;
        try {
            for (Part part : request.getParts()) {
                if (part.getSubmittedFileName() != null) {
                    uploaded = part.getSubmittedFileName();
                    size = part.getSize();
                    break;
                }
            }
        } catch (IOException | ServletException | IllegalStateException e) {
            log.debug("엑셀 임포트 파트 파싱 실패: {}", e.getMessage());
        }
        log.debug("엑셀 임포트(파싱 생략): file={} bytes={}", uploaded, size);

        String importId = Long.toHexString(System.nanoTime());
        Map<String, Object> importFile = new LinkedHashMap<>();
        importFile.put("importid", importId);
        importFile.put("filename", uploaded);
        importFile.put("filesize", String.valueOf(size));
        importFile.put("url", absoluteUrl(request, "/nxExportFile/" + importId + ".xlsx"));

        return NexacroXmlWriter.toEntity(NexacroResponse.ok()
                .add(NexacroDataset.empty("outDs",
                        Collections.singletonList(new NexacroColumn("Column0", "STRING", 256))))
                .add(new NexacroDataset("IMPORTFILES", IMPORT_FILE_COLUMNS).addRow(importFile)));
    }

    /**
     * 엑셀 익스포트 <b>2단계</b> — 실제 파일 다운로드.
     *
     * <p>{@code nexacro._downloadTransferSubmit} 이 숨은 FORM(method=POST, target=숨은 iframe)으로
     * <b>빈 본문 POST</b> 를 날린다. GET 만 매핑하면 405 로 실패하므로 둘 다 받는다.
     * iframe 이 target 이라 {@code Content-Disposition: attachment} 여야 저장 대화상자가 뜬다.
     *
     * <p>저장 파일명은 클라이언트가 {@code exportfilename + ".xlsx"} 로 정하므로 서버 헤더의
     * 파일명은 실제로는 쓰이지 않는다(그래도 RFC 5987 로 정확히 붙인다).
     */
    @RequestMapping(value = "/nxExportFile/{instanceId}.xlsx",
            method = {RequestMethod.POST, RequestMethod.GET})
    @ResponseBody
    public ResponseEntity<byte[]> downloadExportedExcel(@PathVariable("instanceId") String instanceId,
                                                        HttpServletRequest request) {
        if (!LoginController.isLoggedIn(request)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new byte[0]);
        }
        ExportStore.Job job = exports.get(sanitizeInstanceId(instanceId));
        if (job == null) {
            // 만료됐거나 없는 인스턴스. 숨은 iframe 안이라 사용자에게는 아무것도 보이지 않는다.
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(new byte[0]);
        }
        byte[] xlsx = XlsxWriter.write(job);
        String fileName = (job.fileName == null || job.fileName.isEmpty() ? "excel" : job.fileName)
                + ".xlsx";
        return FileController.binary(xlsx,
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                fileName, true);
    }

    /** RESPONSE — 클라이언트가 읽는 컬럼은 instanceid 와 url 둘뿐이다. */
    private static final List<NexacroColumn> EXPORT_RESPONSE_COLUMNS = Arrays.asList(
            new NexacroColumn("instanceid", "STRING", 256),
            new NexacroColumn("url", "STRING", 256));

    /** IMPORTFILES — 클라이언트는 0행의 4번째 컬럼(=url)과 importid 를 본다. */
    private static final List<NexacroColumn> IMPORT_FILE_COLUMNS = Arrays.asList(
            new NexacroColumn("importid", "STRING", 256),
            new NexacroColumn("filename", "STRING", 256),
            new NexacroColumn("filesize", "STRING", 32),
            new NexacroColumn("url", "STRING", 256));

    // =============================================================================
    // 4. 메시징 3종 — 발송하지 않고 성공만 돌려준다
    // =============================================================================

    /**
     * 메일 발송.
     *
     * <p><b>실제로 메일을 보내지 않는다.</b> 이 복제본은 어떤 외부 통신도 하지 않으며(절대 규칙 1),
     * 수신자 주소는 전부 합성값이다. 요청 내용을 로그로만 남기고 {@code ErrorCode=0} 을 돌려준다 —
     * {@code gfn_sendMail} 의 콜백({@code __gfn_sendMailCallback})은 <b>응답 본문을 읽지 않으므로</b>
     * 그것이 클라이언트가 요구하는 계약의 전부다.
     *
     * <p>in: {@code ds_sendList}(email/name/empno).
     * args: subject / text / sender(기본 no_reply@…) / senderName.
     */
    @PostMapping("/ComMail/sendMail.do")
    @ResponseBody
    public ResponseEntity<String> sendMail(HttpServletRequest request) {
        Map<String, String> args = MainController.args(request);
        Map<String, List<Map<String, String>>> in = MainController.inputDatasets(request);
        if (!LoginController.isLoggedIn(request)) {
            return NexacroXmlWriter.toEntity(NexacroResponse.sessionExpired(null));
        }
        int recipients = rowCount(in, "ds_sendList");
        // 발송하지 않는다. 감사 로그처럼 흔적만 남긴다(수신자 주소는 로그에 남기지 않는다).
        log.info("[발송 안 함] 메일 요청: subject={} sender={} 수신자={}건",
                args.get("subject"), args.get("sender"), recipients);
        return NexacroXmlWriter.toEntity(NexacroResponse.ok());
    }

    /**
     * SMS 발송.
     *
     * <p><b>실제로 문자를 보내지 않는다.</b> 로그만 남기고 {@code ErrorCode=0}.
     * in: {@code ds_sendUserList}(rcvePhone/rcveNm/rcveMsg), {@code ds_sendInfo}(subject/msg/sendDate/callback).
     * 화면 코드가 args 를 주지 않지만 ComService 가 공통 3개(__PRGM_ID__ 등)를 붙인다.
     */
    @PostMapping("/SendMsg/sendSms.do")
    @ResponseBody
    public ResponseEntity<String> sendSms(HttpServletRequest request) {
        Map<String, List<Map<String, String>>> in = MainController.inputDatasets(request);
        if (!LoginController.isLoggedIn(request)) {
            return NexacroXmlWriter.toEntity(NexacroResponse.sessionExpired(null));
        }
        Map<String, String> info = NexacroXmlReader.firstRow(in, "ds_sendInfo");
        // 발송하지 않는다. 전화번호는 로그에 남기지 않는다.
        log.info("[발송 안 함] SMS 요청: subject={} 수신자={}건",
                info.get("subject"), rowCount(in, "ds_sendUserList"));
        return NexacroXmlWriter.toEntity(NexacroResponse.ok());
    }

    /**
     * 알림톡(카카오) 발송.
     *
     * <p><b>실제로 발송하지 않는다.</b> 메시징 3종 중 유일하게 화면에서 실사용(2건)되지만,
     * 계약은 동일하게 {@code ErrorCode=0} 뿐이다.
     *
     * <p>in: {@code ds_sendUserList}(rcvePhone/rcveNm/rcveMsg/rcveUserId).
     * args: tmplatCd / subject / title / msg / caller / useFailback (따옴표 없이 붙는다).
     * 발신번호 정규화는 클라이언트가 이미 끝내서 보내므로 서버가 검증할 필요가 없다.
     */
    @PostMapping("/SendKakao/send.do")
    @ResponseBody
    public ResponseEntity<String> sendKakao(HttpServletRequest request) {
        Map<String, String> args = MainController.args(request);
        Map<String, List<Map<String, String>>> in = MainController.inputDatasets(request);
        if (!LoginController.isLoggedIn(request)) {
            return NexacroXmlWriter.toEntity(NexacroResponse.sessionExpired(null));
        }
        // 발송하지 않는다.
        log.info("[발송 안 함] 알림톡 요청: tmplatCd={} title={} 수신자={}건",
                args.get("tmplatCd"), args.get("title"), rowCount(in, "ds_sendUserList"));
        return NexacroXmlWriter.toEntity(NexacroResponse.ok());
    }

    // =============================================================================
    // 5. 파일 첨부를 동반하는 업무 저장 엔드포인트
    // =============================================================================

    /**
     * 공간사용신청 — 날짜별 예약 현황.
     *
     * <p>in: {@code ds_cond}(yyyy/mm/dd/fieldId) / out: {@code ds_list}.
     * 성공 콜백 {@code fn_setTimetable} 은 각 행의 <b>{@code stTime} 만</b> 읽어
     * {@code cl9}~{@code cl20} 셀을 "예약됨" 으로 칠한다 → stTime 은 9~20 정수 문자열이어야 한다.
     */
    @PostMapping("/extSspCSpaceUseApply/selectSchedule.do")
    @ResponseBody
    public ResponseEntity<String> spaceSelectSchedule(HttpServletRequest request) {
        Map<String, List<Map<String, String>>> in = MainController.inputDatasets(request);
        if (!LoginController.isLoggedIn(request)) {
            return NexacroXmlWriter.toEntity(NexacroResponse.sessionExpired(null));
        }
        if (!in.containsKey("ds_cond")) {
            return NexacroXmlWriter.toEntity(NexacroResponse.missingDataset("ds_cond"));
        }
        Map<String, String> cond = NexacroXmlReader.firstRow(in, "ds_cond");
        String yyyy = nvl(cond.get("yyyy"));
        String mm = pad2(cond.get("mm"));
        String dd = pad2(cond.get("dd"));
        String fieldId = nvl(cond.get("fieldId"));

        return NexacroXmlWriter.toEntity(NexacroResponse.ok()
                .add(new NexacroDataset("ds_list", SPACE_SCHEDULE_COLUMNS)
                        .addRows(spaceReservations(yyyy, mm, dd, fieldId))));
    }

    /**
     * 공간사용신청 저장.
     *
     * <p>in: {@code ds_mst}(신청 마스터 + 첨부 파일명), {@code ds_save}(선택한 시간대 목록).
     * outds 가 없으므로 {@code ErrorCode=0} 만 있으면 되고, 클라이언트는 이어서
     * {@code gfn_setStatus('save')} 후 {@code fn_search} 로 재조회한다.
     *
     * <p><b>실제로 저장하지 않는다</b> — 픽스처는 읽기 전용이라 재조회하면 원래 목록이 다시 나온다.
     */
    @PostMapping("/extSspCSpaceUseApply/save.do")
    @ResponseBody
    public ResponseEntity<String> spaceSave(HttpServletRequest request) {
        Map<String, List<Map<String, String>>> in = MainController.inputDatasets(request);
        if (!LoginController.isLoggedIn(request)) {
            return NexacroXmlWriter.toEntity(NexacroResponse.sessionExpired(null));
        }
        Map<String, String> mst = NexacroXmlReader.firstRow(in, "ds_mst");
        log.debug("[저장 안 함] 공간사용신청: fieldId={} subject={} 첨부={} 시간대={}건",
                mst.get("fieldId"), mst.get("subject"), mst.get("fileOngNm"),
                rowCount(in, "ds_save"));
        return NexacroXmlWriter.toEntity(NexacroResponse.ok());
    }

    /**
     * 분납신청 저장.
     *
     * <p>in: {@code ds_payResult=ds_payResult:A} — {@code :A} 플래그라 <b>전체 행</b>이 온다
     * (변경행만이 아니다). args: studId / schYearRcd / smtRcd / payCloseDt / divPayTypeCd(기본 2MON).
     *
     * <p>클라이언트는 <b>성공/실패 콜백 양쪽에서</b> {@code fn_search()} 를 다시 부르므로
     * ErrorCode 가 무엇이든 화면은 재조회로 복귀한다.
     */
    @PostMapping("/ExtCrsCDivPayAply/save.do")
    @ResponseBody
    public ResponseEntity<String> divPaySave(HttpServletRequest request) {
        Map<String, String> args = MainController.args(request);
        Map<String, List<Map<String, String>>> in = MainController.inputDatasets(request);
        if (!LoginController.isLoggedIn(request)) {
            return NexacroXmlWriter.toEntity(NexacroResponse.sessionExpired(null));
        }
        log.debug("[저장 안 함] 분납신청: studId={} {}/{} divPayTypeCd={} 행={}건",
                args.get("studId"), args.get("schYearRcd"), args.get("smtRcd"),
                args.get("divPayTypeCd"), rowCount(in, "ds_payResult"));
        return NexacroXmlWriter.toEntity(NexacroResponse.ok());
    }

    /**
     * 분납신청 취소. inds 없이 args 만 온다(studId / schYearRcd / smtRcd / divPayNo).
     */
    @PostMapping("/ExtCrsCDivPayAply/delete.do")
    @ResponseBody
    public ResponseEntity<String> divPayDelete(HttpServletRequest request) {
        Map<String, String> args = MainController.args(request);
        if (!LoginController.isLoggedIn(request)) {
            return NexacroXmlWriter.toEntity(NexacroResponse.sessionExpired(null));
        }
        log.debug("[삭제 안 함] 분납신청 취소: studId={} divPayNo={}",
                args.get("studId"), args.get("divPayNo"));
        return NexacroXmlWriter.toEntity(NexacroResponse.ok());
    }

    /**
     * 우편용 증명서 발급 신청 저장.
     *
     * <p>in: {@code ds_list=ds_list:U} — {@code :U} 라 <b>변경된 행만</b> 오고 update 행은
     * {@code <OrgRow>} 를 자식으로 갖는다. outds 가 없으므로 {@code ErrorCode=0} 만 필요하며
     * 클라이언트는 이어서 {@code fn_search} 로 재조회한다.
     *
     * <p>이 화면의 <b>조회</b> 3종(selectCertSheetKind / selectList / selectIsBookRent)은
     * sController 가 {@code ComServiceAction} 이라 {@code /nx/doAction.do} 담당이다(여기 아님).
     */
    @PostMapping("/ExtCertiIssueReq/save.do")
    @ResponseBody
    public ResponseEntity<String> certiIssueSave(HttpServletRequest request) {
        String body = MainController.readBody(request);
        if (!LoginController.isLoggedIn(request)) {
            return NexacroXmlWriter.toEntity(NexacroResponse.sessionExpired(null));
        }
        Map<String, List<Map<String, String>>> in;
        Map<String, List<String>> types;
        try {
            in = NexacroXmlReader.read(body);
            types = NexacroXmlReader.readRowTypes(body);
        } catch (IllegalArgumentException e) {
            return NexacroXmlWriter.toEntity(
                    NexacroResponse.error(NexacroResponse.ERROR_PROTOCOL, e.getMessage()));
        }
        log.debug("[저장 안 함] 증명서 발급 신청: 행={}건 rowType={}",
                rowCount(in, "ds_list"), types.get("ds_list"));
        return NexacroXmlWriter.toEntity(NexacroResponse.ok());
    }

    /** 공간사용신청 예약 현황 ds_list — 화면 ColumnInfo 16컬럼 그대로. */
    private static final List<NexacroColumn> SPACE_SCHEDULE_COLUMNS = Collections.unmodifiableList(
            Arrays.asList(
                    new NexacroColumn("rowCheck", "STRING", 32),
                    new NexacroColumn("rowListNum", "BIGDECIMAL", 8),
                    new NexacroColumn("refKey", "STRING", 32),
                    new NexacroColumn("fieldId", "STRING", 32),
                    new NexacroColumn("reservDt", "STRING", 32),
                    new NexacroColumn("stTime", "STRING", 32),
                    new NexacroColumn("endTime", "STRING", 32),
                    new NexacroColumn("status", "STRING", 32),
                    new NexacroColumn("crtDthr", "STRING", 32),
                    new NexacroColumn("crtUserId", "STRING", 32),
                    new NexacroColumn("crtPgmId", "STRING", 32),
                    new NexacroColumn("crtIpMac", "STRING", 32),
                    new NexacroColumn("updDthr", "STRING", 32),
                    new NexacroColumn("updUserId", "STRING", 32),
                    new NexacroColumn("updPgmId", "STRING", 32),
                    new NexacroColumn("updIpMac", "STRING", 32)));

    /**
     * 합성 예약 현황. 날짜+장소로 결정되는 고정 패턴이라 같은 조건이면 항상 같은 결과다.
     * 시간은 화면 타임테이블 범위(9~20시)를 벗어나지 않는다.
     */
    private static List<Map<String, Object>> spaceReservations(String yyyy, String mm, String dd,
                                                               String fieldId) {
        String reservDt = yyyy + mm + dd;
        int seed = Math.abs((reservDt + "#" + fieldId).hashCode());
        int[] hours = {9 + (seed % 4), 13 + (seed % 3), 18 + (seed % 2)};
        List<Map<String, Object>> rows = new ArrayList<>(hours.length);
        for (int i = 0; i < hours.length; i++) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("rowCheck", "0");
            row.put("rowListNum", String.valueOf(i + 1));
            row.put("refKey", "SSP" + reservDt + String.format(Locale.ROOT, "%02d", hours[i]));
            row.put("fieldId", fieldId);
            row.put("reservDt", reservDt);
            row.put("stTime", String.valueOf(hours[i]));
            row.put("endTime", String.valueOf(hours[i] + 1));
            row.put("status", "CSR10301");
            row.put("crtDthr", reservDt + "090000");
            row.put("crtUserId", FixtureRepository.DEMO_STUDENT_NO);
            row.put("crtPgmId", "extSspCSpaceUseApply");
            row.put("crtIpMac", "127.0.0.1");
            rows.add(row);
        }
        return rows;
    }

    // =============================================================================
    // 내부 헬퍼
    // =============================================================================

    private static String nvl(String v) {
        return v == null ? "" : v;
    }

    private static String pad2(String v) {
        String s = nvl(v).trim();
        if (s.isEmpty()) {
            return "01";
        }
        return s.length() == 1 ? "0" + s : s;
    }

    private static int rowCount(Map<String, List<Map<String, String>>> in, String dsId) {
        List<Map<String, String>> rows = (in == null) ? null : in.get(dsId);
        return rows == null ? 0 : rows.size();
    }

    private static ResponseEntity<String> html(String body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(new MediaType("text", "html", StandardCharsets.UTF_8));
        headers.setCacheControl("no-store, no-cache, must-revalidate");
        headers.setPragma("no-cache");
        return new ResponseEntity<>(body, headers, HttpStatus.OK);
    }

    /**
     * 절대 URL 생성.
     *
     * <p>엑셀 2단계 다운로드는 숨은 관리 프레임({@code nexacro._managerFrameDoc}) 안에서 만들어진
     * FORM 의 action 으로 쓰인다. 그 프레임의 base URL 을 신뢰할 수 없으므로 루트 상대경로가 아니라
     * 절대 URL 을 준다. 프록시 헤더는 신뢰하지 않는다(요청 라인 값만 쓴다).
     */
    private static String absoluteUrl(HttpServletRequest request, String path) {
        StringBuilder sb = new StringBuilder(64);
        String scheme = request.getScheme();
        int port = request.getServerPort();
        sb.append(scheme).append("://").append(request.getServerName());
        boolean defaultPort = ("http".equals(scheme) && port == 80)
                || ("https".equals(scheme) && port == 443);
        if (!defaultPort && port > 0) {
            sb.append(':').append(port);
        }
        sb.append(path);
        return sb.toString();
    }

    /** 인스턴스 ID 는 맵 키로만 쓰지만, 로그/URL 오염을 막기 위해 영숫자만 남긴다. */
    private static String sanitizeInstanceId(String raw) {
        if (raw == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length() && sb.length() < 64; i++) {
            char c = raw.charAt(i);
            if ((c >= '0' && c <= '9') || (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')) {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    /** {@code range} 는 "sheet1!A1" 형식이다. 없으면 그리드 id, 그것도 없으면 Sheet1. */
    private static String sheetNameOf(String range, String item) {
        String r = nvl(range).trim();
        int bang = r.indexOf('!');
        String name = (bang > 0) ? r.substring(0, bang) : (bang == 0 ? "" : r);
        if (name.isEmpty()) {
            name = nvl(item).trim();
        }
        if (name.isEmpty()) {
            name = "Sheet1";
        }
        return XlsxWriter.safeSheetName(name);
    }

    /** CELL 행 → 문자열 리스트. 값은 {@code 표시문자열 + U+001D + 스타일인덱스} 이므로 앞부분만 쓴다. */
    private static List<String> toCellRow(Map<String, String> row) {
        int max = -1;
        for (String key : row.keySet()) {
            int idx = columnIndex(key);
            if (idx > max) {
                max = idx;
            }
        }
        List<String> out = new ArrayList<>(Math.max(0, max + 1));
        for (int i = 0; i <= max; i++) {
            String raw = row.get("Column" + i);
            out.add(stripStyleSuffix(raw));
        }
        return out;
    }

    /** "Column12" → 12. 형식이 다르면 -1. */
    private static int columnIndex(String key) {
        if (key == null || !key.startsWith("Column")) {
            return -1;
        }
        try {
            return Integer.parseInt(key.substring(6));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /**
     * CELL 값의 스타일 꼬리표를 잘라낸다.
     *
     * <p>{@code _pExportItem} 이
     * {@code _ds_cell.setColumn(row, "ColumnN", 표시문자열 + _br + 스타일인덱스)} 로 넣는데
     * {@code _br} 은 {@code String.fromCharCode(29)} — GROUP SEPARATOR(U+001D) 다.
     */
    private static final char CELL_STYLE_SEPARATOR = '\u001D';

    /** XML 폴백 경로에서 구분자를 U+001D 대신 쓰는 대체 문자(사설 사용 영역). */
    private static final char CELL_STYLE_SEPARATOR_ALT = '\uE01D';

    private static String stripStyleSuffix(String value) {
        if (value == null) {
            return "";
        }
        int sep = value.indexOf(CELL_STYLE_SEPARATOR);
        if (sep < 0) {
            sep = value.indexOf(CELL_STYLE_SEPARATOR_ALT);
        }
        return (sep < 0) ? value : value.substring(0, sep);
    }

    /**
     * XML 1.0 이 허용하지 않는 C0 제어문자를 걷어낸다.
     *
     * <p>원본 {@code nexacro._encodeXml} 은 {@code & " ' < > \r \n \t} 와 공백만 인코딩하므로
     * CELL 값의 스타일 구분자(U+001D)가 XML 본문에 <b>날것으로</b> 실린다. 표준 파서는 이런 문서를
     * 통째로 거부하기 때문에 구분자를 사설 사용 영역 문자로 치환하고 나머지 제어문자는 버린다.
     * (실제 익스포트는 SSV 로 오므로 이 경로는 방어용이다.)
     */
    static String sanitizeXmlControlChars(String body) {
        if (body == null) {
            return "";
        }
        StringBuilder sb = null;
        for (int i = 0; i < body.length(); i++) {
            char c = body.charAt(i);
            boolean illegal = (c < 0x20 && c != '\t' && c != '\n' && c != '\r');
            if (!illegal) {
                if (sb != null) {
                    sb.append(c);
                }
                continue;
            }
            if (sb == null) {
                sb = new StringBuilder(body.length());
                sb.append(body, 0, i);
            }
            if (c == CELL_STYLE_SEPARATOR) {
                sb.append(CELL_STYLE_SEPARATOR_ALT);
            }
        }
        return (sb == null) ? body : sb.toString();
    }

    // =============================================================================
    // SSV(Separated Value) 요청 파서
    // =============================================================================

    /**
     * Nexacro SSV 스트림 리더.
     *
     * <p>{@code _pTransactionItem.__serializeSSV} / {@code _pDataset.saveSSV} 가 만드는 형식:
     * <pre>
     *   SSV:utf-8&lt;RS&gt;
     *   key=value&lt;RS&gt;                                     ← 파라미터(있을 때만)
     *   Dataset:CELL&lt;RS&gt;
     *   _RowType_&lt;US&gt;Column0:STRING(256)&lt;US&gt;…&lt;RS&gt;    ← 컬럼 정의
     *   N&lt;US&gt;값0&lt;US&gt;값1…&lt;RS&gt;                          ← 행(N/I/U/D)
     *   &lt;RS&gt;                                              ← 데이터셋 끝
     * </pre>
     * 구분자는 environment.xml.js 에 재정의가 없으므로 기본값
     * RS={@code 0x1E}, US={@code 0x1F} 다. 값이 {@code 0x03}(ETX) 한 글자면 undefined 를 뜻하므로
     * <b>키 자체를 넣지 않는다</b>({@link NexacroXmlReader} 의 NULL 규약과 동일).
     */
    static final class SsvReader {

        private static final char RS = 0x1E;
        private static final char US = 0x1F;
        private static final String ETX = String.valueOf((char) 0x03);

        private SsvReader() {
        }

        static boolean looksLikeSsv(String body) {
            if (body == null) {
                return false;
            }
            int i = 0;
            while (i < body.length() && Character.isWhitespace(body.charAt(i))) {
                i++;
            }
            return body.startsWith("SSV", i);
        }

        /** {@code {datasetId: [ {colId: value}, … ]}}. XML 리더와 같은 형태로 돌려준다. */
        static Map<String, List<Map<String, String>>> read(String body) {
            Map<String, List<Map<String, String>>> out = new LinkedHashMap<>();
            if (body == null || body.isEmpty()) {
                return out;
            }
            String currentDs = null;
            List<String> columns = new ArrayList<>();
            for (String record : split(body, RS)) {
                if (record.isEmpty()) {
                    currentDs = null;              // 데이터셋 종료
                    columns = new ArrayList<>();
                    continue;
                }
                if (record.startsWith("Dataset:")) {
                    currentDs = record.substring("Dataset:".length()).trim();
                    columns = new ArrayList<>();
                    out.computeIfAbsent(currentDs, k -> new ArrayList<>());
                    continue;
                }
                if (currentDs == null) {
                    continue;                      // "SSV:utf-8" 헤더와 파라미터 레코드
                }
                if (record.startsWith("_RowType_")) {
                    columns = parseColumns(record);
                    continue;
                }
                if (record.startsWith("_Const_")) {
                    continue;                      // 상수 컬럼은 이 복제본에서 쓰지 않는다
                }
                List<String> fields = split(record, US);
                if (fields.isEmpty()) {
                    continue;
                }
                String rowType = fields.get(0);
                if (rowType.length() != 1 || "O".equalsIgnoreCase(rowType)) {
                    continue;                      // OrgRow(변경 전 값)는 제외한다
                }
                Map<String, String> row = new LinkedHashMap<>();
                for (int i = 1; i < fields.size(); i++) {
                    int col = i - 1;
                    if (col >= columns.size()) {
                        break;
                    }
                    String value = fields.get(i);
                    if (ETX.equals(value)) {
                        continue;                  // undefined → 키 없음(= NULL)
                    }
                    row.put(columns.get(col), value);
                }
                out.get(currentDs).add(row);
            }
            return out;
        }

        /** {@code _RowType_<US>id:TYPE(size)[:prop[:sumtext]]…} 에서 컬럼 id 만 뽑는다. */
        private static List<String> parseColumns(String record) {
            List<String> ids = new ArrayList<>();
            List<String> fields = split(record, US);
            for (int i = 1; i < fields.size(); i++) {
                String def = fields.get(i);
                int colon = def.indexOf(':');
                ids.add((colon < 0 ? def : def.substring(0, colon)).trim());
            }
            return ids;
        }

        /** {@code String.split} 과 달리 빈 조각을 전부 보존하고 정규식을 쓰지 않는다. */
        private static List<String> split(String s, char sep) {
            List<String> out = new ArrayList<>();
            int start = 0;
            for (int i = 0; i < s.length(); i++) {
                if (s.charAt(i) == sep) {
                    out.add(s.substring(start, i));
                    start = i + 1;
                }
            }
            out.add(s.substring(start));
            return out;
        }
    }

    // --- COMMAND.format 의 머리글 파싱 -------------------------------------------

    private static final Pattern HEAD_BLOCK = Pattern.compile("<Head>(.*?)</Head>", Pattern.DOTALL);
    private static final Pattern CELL_TAG = Pattern.compile("<Cell\\s+([^>]*?)/>", Pattern.DOTALL);
    private static final Pattern ATTR = Pattern.compile("(\\w+)=\"([^\"]*)\"");

    /**
     * {@code COMMAND.format} 의 {@code <Head>} 블록에서 머리글 텍스트를 뽑는다.
     *
     * <p>{@code _makeFormat} 이 만드는 구조:
     * {@code <Formats><Format><Columns/><Rows/><Head><Cell row=".." col=".." text=".."/>…</Head>…}.
     * 병합(rowspan/colspan)은 무시하고 시작 좌표에만 텍스트를 놓는다 — 자리표시자로 충분하다.
     */
    static List<List<String>> parseHeadRows(String format) {
        List<List<String>> rows = new ArrayList<>();
        if (format == null || format.isEmpty()) {
            return rows;
        }
        Matcher head = HEAD_BLOCK.matcher(format);
        if (!head.find()) {
            return rows;
        }
        Matcher cell = CELL_TAG.matcher(head.group(1));
        while (cell.find()) {
            Map<String, String> attrs = new LinkedHashMap<>();
            Matcher a = ATTR.matcher(cell.group(1));
            while (a.find()) {
                attrs.put(a.group(1), a.group(2));
            }
            int r = intOf(attrs.get("row"), 0);
            int c = intOf(attrs.get("col"), 0);
            String text = decodeXml(attrs.get("text"));
            if (text.isEmpty()) {
                continue;
            }
            while (rows.size() <= r) {
                rows.add(new ArrayList<>());
            }
            List<String> line = rows.get(r);
            while (line.size() <= c) {
                line.add("");
            }
            line.set(c, text);
        }
        return rows;
    }

    private static int intOf(String v, int fallback) {
        if (v == null || v.trim().isEmpty()) {
            return fallback;
        }
        try {
            return Integer.parseInt(v.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    /** {@code nexacro._encodeXml} 로 인코딩된 속성값을 되돌린다({@code &#N;} 과 5대 엔티티만). */
    private static String decodeXml(String v) {
        if (v == null || v.indexOf('&') < 0) {
            return v == null ? "" : v;
        }
        StringBuilder sb = new StringBuilder(v.length());
        int i = 0;
        while (i < v.length()) {
            char c = v.charAt(i);
            if (c != '&') {
                sb.append(c);
                i++;
                continue;
            }
            int end = v.indexOf(';', i + 1);
            if (end < 0 || end - i > 10) {
                sb.append(c);
                i++;
                continue;
            }
            String entity = v.substring(i + 1, end);
            String decoded = null;
            if (entity.startsWith("#")) {
                try {
                    int cp = entity.startsWith("#x") || entity.startsWith("#X")
                            ? Integer.parseInt(entity.substring(2), 16)
                            : Integer.parseInt(entity.substring(1));
                    decoded = new String(Character.toChars(cp));
                } catch (RuntimeException ignore) {
                    decoded = null;
                }
            } else if ("amp".equals(entity)) {
                decoded = "&";
            } else if ("lt".equals(entity)) {
                decoded = "<";
            } else if ("gt".equals(entity)) {
                decoded = ">";
            } else if ("quot".equals(entity)) {
                decoded = "\"";
            } else if ("apos".equals(entity)) {
                decoded = "'";
            }
            if (decoded == null) {
                sb.append(c);
                i++;
            } else {
                sb.append(decoded);
                i = end + 1;
            }
        }
        return sb.toString();
    }

    // =============================================================================
    // iframe 호스트 페이지 본문
    // =============================================================================

    /**
     * iframe → 폼 통지 헬퍼.
     *
     * <p>런타임이 iframe 로드 시 {@code contentWindow.NEXACROWEBBROWSER} 에 WebBrowser 컴포넌트를
     * 심는다. {@code WebCommander.on_notify_onusernotify} 는 userdata 가 {@code [WC]} 로 시작하면
     * JSON 을 파싱해 {@code eventId} 커맨드를 발화한다.
     */
    private static final String WC_NOTIFY_JS =
            "function nwasSend(payload){\n"
                    + "  try {\n"
                    + "    if (window.nexacro && typeof window.nexacro.fireUserNotify === 'function') {\n"
                    + "      window.nexacro.fireUserNotify(payload); return true;\n"
                    + "    }\n"
                    + "  } catch (e) {}\n"
                    + "  try {\n"
                    + "    var b = window.NEXACROWEBBROWSER;\n"
                    + "    if (b && typeof b.on_fire_onusernotify === 'function') {\n"
                    + "      b.on_fire_onusernotify(b, payload); return true;\n"
                    + "    }\n"
                    + "  } catch (e) {}\n"
                    + "  return false;\n"
                    + "}\n"
                    // 런타임은 iframe 의 load 핸들러에서 NEXACROWEBBROWSER 를 심는다. 이 스크립트는
                    // 그보다 먼저 돌기 때문에 첫 통지는 실패할 수 있다 → 잠깐 재시도한다(최대 ~3초).
                    + "function nwasNotify(eventId, data){\n"
                    + "  var payload = '[WC]' + JSON.stringify(data === undefined\n"
                    + "      ? {eventId: eventId} : {eventId: eventId, data: data});\n"
                    + "  if (nwasSend(payload)) { return; }\n"
                    + "  var tries = 0;\n"
                    + "  var timer = setInterval(function(){\n"
                    + "    if (nwasSend(payload) || ++tries > 60) { clearInterval(timer); }\n"
                    + "  }, 50);\n"
                    + "}\n";

    private static final String HOST_CSS =
            "<style>\n"
                    + "html,body{margin:0;padding:0;height:100%;"
                    + "font-family:'Malgun Gothic','맑은 고딕',AppleGothic,sans-serif;"
                    + "font-size:12px;color:#333;background:#f4f6f9;}\n"
                    + ".nwas-host{box-sizing:border-box;height:100%;padding:16px;overflow:auto;}\n"
                    + ".nwas-card{background:#fff;border:1px solid #d7dde5;border-radius:4px;"
                    + "padding:16px;max-width:760px;}\n"
                    + ".nwas-card h1{margin:0 0 8px;font-size:14px;color:#1f4e79;}\n"
                    + ".nwas-card p{margin:0 0 12px;line-height:1.6;color:#666;}\n"
                    + "table.nwas-kv{border-collapse:collapse;width:100%;}\n"
                    + "table.nwas-kv th,table.nwas-kv td{border:1px solid #e3e8ee;padding:6px 8px;"
                    + "text-align:left;vertical-align:top;word-break:break-all;}\n"
                    + "table.nwas-kv th{background:#f0f3f7;width:140px;white-space:nowrap;}\n"
                    + "</style>\n";

    private static String reportHostPage() {
        return "<!DOCTYPE html>\n<html lang=\"ko\"><head><meta charset=\"UTF-8\">"
                + "<title>리포트 미리보기</title>\n" + HOST_CSS + "</head><body>\n"
                + "<div class=\"nwas-host\"><div class=\"nwas-card\" id=\"nwasReport\">\n"
                + "<h1>리포트 미리보기</h1>\n"
                + "<p>m-Report 서브시스템(.mrd 렌더러)은 상용 제품이라 이 복제본에 포함되어 있지 않습니다.<br>"
                + "화면이 넘긴 리포트 파라미터만 표시합니다.</p>\n"
                + "<div id=\"nwasReportParams\">리포트 요청을 기다리는 중…</div>\n"
                + "</div></div>\n<script>\n" + WC_NOTIFY_JS
                + "function nwasEscape(v){\n"
                + "  return String(v).replace(/[&<>\"']/g, function(c){\n"
                + "    return {'&':'&amp;','<':'&lt;','>':'&gt;','\"':'&quot;',\"'\":'&#39;'}[c];\n"
                + "  });\n"
                + "}\n"
                // gfn_resetReportForm 이 openReport(false) 를 호출한다 → 불리언/undefined 도 견뎌야 한다.
                + "window.fn_openReport = function(params){\n"
                + "  var box = document.getElementById('nwasReportParams');\n"
                + "  if (!params || typeof params !== 'object') {\n"
                + "    box.innerHTML = '리포트 요청을 기다리는 중…';\n"
                + "    return;\n"
                + "  }\n"
                + "  var keys = ['mrdFile','serviceNm','mrdRv','options'];\n"
                + "  var html = '<table class=\"nwas-kv\">';\n"
                + "  for (var i = 0; i < keys.length; i++) {\n"
                + "    var v = params[keys[i]];\n"
                + "    if (v === undefined || v === null) { v = ''; }\n"
                + "    if (typeof v === 'object') { try { v = JSON.stringify(v); } catch (e) { v = ''; } }\n"
                + "    html += '<tr><th>' + keys[i] + '</th><td>' + nwasEscape(v) + '</td></tr>';\n"
                + "  }\n"
                + "  html += '</table>';\n"
                + "  box.innerHTML = html;\n"
                + "};\n"
                + "nwasNotify('onReady');\n"
                + "</script>\n</body></html>\n";
    }

    private static String previewerHostPage(String previewType, String previewUrl) {
        // 쿼리스트링으로 온 값은 그대로 JS 리터럴에 넣지 않고 JSON 인코딩해서 넘긴다.
        String initType = jsString(previewType);
        String initUrl = jsString(previewUrl);
        return "<!DOCTYPE html>\n<html lang=\"ko\"><head><meta charset=\"UTF-8\">"
                + "<title>미리보기</title>\n" + HOST_CSS
                + "<style>#nwasViewer{width:100%;height:100%;border:0;background:#fff;}"
                + ".nwas-viewer-wrap{height:100%;padding:0;}</style>\n"
                + "</head><body>\n"
                + "<div class=\"nwas-host nwas-viewer-wrap\" id=\"nwasViewerHost\">\n"
                + "<div class=\"nwas-card\" id=\"nwasViewerEmpty\"><h1>미리보기</h1>"
                + "<p>표시할 파일이 지정되지 않았습니다.</p></div>\n"
                + "</div>\n<script>\n" + WC_NOTIFY_JS
                + "function nwasRender(type, url){\n"
                + "  var host = document.getElementById('nwasViewerHost');\n"
                + "  if (!url) {\n"
                + "    host.innerHTML = '<div class=\"nwas-card\"><h1>미리보기</h1>"
                + "<p>표시할 파일이 지정되지 않았습니다.</p></div>';\n"
                + "    return;\n"
                + "  }\n"
                // 같은 출처의 상대/절대 경로만 허용한다. javascript: 같은 스킴이 들어오면 무시한다.
                + "  var safe = document.createElement('a');\n"
                + "  safe.href = url;\n"
                + "  if (safe.protocol !== 'http:' && safe.protocol !== 'https:') {\n"
                + "    host.innerHTML = '<div class=\"nwas-card\"><h1>미리보기</h1>"
                + "<p>지원하지 않는 주소입니다.</p></div>';\n"
                + "    return;\n"
                + "  }\n"
                + "  host.innerHTML = '';\n"
                + "  var el;\n"
                + "  if (String(type).toLowerCase() === 'image') {\n"
                + "    el = document.createElement('img');\n"
                + "    el.style.maxWidth = '100%';\n"
                + "  } else {\n"
                + "    el = document.createElement('iframe');\n"
                + "    el.id = 'nwasViewer';\n"
                + "  }\n"
                + "  el.src = safe.href;\n"
                + "  host.appendChild(el);\n"
                + "}\n"
                // gfn_resetPreviewer 가 openViewer({}) 를 보내므로 빈 객체를 견뎌야 한다.
                + "window.fn_openViewer = function(params){\n"
                + "  params = (params && typeof params === 'object') ? params : {};\n"
                + "  nwasRender(params.previewType || '', params.previewUrl || '');\n"
                + "};\n"
                + "(function(){\n"
                + "  var t = " + initType + ", u = " + initUrl + ";\n"
                + "  if (u) { nwasRender(t, u); }\n"
                + "})();\n"
                + "nwasNotify('onReady');\n"
                + "</script>\n</body></html>\n";
    }

    private static String wysiwygHostPage() {
        return "<!DOCTYPE html>\n<html lang=\"ko\"><head><meta charset=\"UTF-8\">"
                + "<title>에디터</title>\n" + HOST_CSS
                + "<style>#nwasEditor{box-sizing:border-box;width:100%;height:100%;min-height:160px;"
                + "border:1px solid #d7dde5;padding:8px;background:#fff;overflow:auto;}"
                + ".nwas-editor-wrap{height:100%;padding:8px;}</style>\n"
                + "</head><body>\n"
                + "<div class=\"nwas-host nwas-editor-wrap\">"
                + "<div id=\"nwasEditor\" contenteditable=\"true\"></div></div>\n"
                + "<script>\n" + WC_NOTIFY_JS
                + "var nwasEditor = document.getElementById('nwasEditor');\n"
                + "var nwasReadOnly = false;\n"
                + "window.setReadOnly = function(flag){\n"
                + "  nwasReadOnly = !!flag;\n"
                + "  nwasEditor.setAttribute('contenteditable', nwasReadOnly ? 'false' : 'true');\n"
                + "};\n"
                // CTF: 원본 동작 그대로 — Wysiwyg.on_apply_option 이 this.option 이 아니라 미정의 전역
                // option 을 참조해 매번 ReferenceError 를 낸다(try/catch 로 삼켜지고 경고만 남는다).
                // 서버 페이지는 정상 인자를 받을 준비만 해 두면 된다.
                + "window.setOption = function(json){ /* 옵션은 이 자리표시자에서 사용하지 않는다 */ };\n"
                + "window.setEditData = function(value, isNull){\n"
                + "  nwasEditor.textContent = (isNull || value === undefined || value === null)\n"
                + "      ? '' : String(value);\n"
                + "};\n"
                + "window.getEditData = function(){ return nwasEditor.innerHTML; };\n"
                + "window.loadEditer = function(){\n"
                + "  nwasEditor.textContent = '';\n"
                // _isReady 는 이 통지로만 true 가 된다. 없으면 입력이 데이터셋에 반영되지 않고
                // 대기 커서도 풀리지 않는다.
                + "  nwasNotify('onReady');\n"
                + "};\n"
                + "nwasEditor.addEventListener('input', function(){ nwasNotify('onChanged'); });\n"
                + "nwasEditor.addEventListener('keydown', function(){ nwasNotify('onKeydown'); });\n"
                + "nwasEditor.addEventListener('focus', function(){ nwasNotify('onFocus'); });\n"
                + "nwasEditor.addEventListener('blur', function(){ nwasNotify('onBlur'); });\n"
                + "nwasNotify('onReady');\n"
                + "</script>\n</body></html>\n";
    }

    /** 문자열을 JS 리터럴로 안전하게 감싼다(스크립트 종료 시퀀스 포함 차단). */
    private static String jsString(String v) {
        String s = (v == null) ? "" : v;
        StringBuilder sb = new StringBuilder(s.length() + 8);
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"':  sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '<':  sb.append("\\u003c"); break;
                case '>':  sb.append("\\u003e"); break;
                case '&':  sb.append("\\u0026"); break;
                case '\'': sb.append("\\u0027"); break;
                default:
                    if (c < 0x20) {
                        sb.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
            }
        }
        sb.append('"');
        return sb.toString();
    }

    // =============================================================================
    // 엑셀 익스포트 누적 저장소
    // =============================================================================

    /**
     * 진행 중인 엑셀 익스포트를 인스턴스 단위로 모아 둔다.
     *
     * <p>그리드 배열을 내보내면 아이템마다 POST 가 오고, 매 회 같은 instanceid 가 실려온다.
     * 마지막 응답의 url 로 다운로드가 일어나므로 그때까지 시트를 누적해야 한다.
     * 한도를 넘거나 오래된 작업은 버린다(메모리 보호).
     */
    static final class ExportStore {

        /** 만료 시간(밀리초). 다운로드는 보통 응답 직후에 일어난다. */
        private static final long TTL_MILLIS = 10 * 60 * 1000L;

        private final int capacity;
        private final LinkedHashMap<String, Job> jobs;

        ExportStore(int capacity) {
            this.capacity = Math.max(1, capacity);
            this.jobs = new LinkedHashMap<String, Job>(16, 0.75f, false) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Job> eldest) {
                    return size() > ExportStore.this.capacity;
                }
            };
        }

        /** 기존 인스턴스를 잇거나 새로 만든다. */
        synchronized Job open(String instanceId, String fileName) {
            purgeExpired();
            Job job = (instanceId == null || instanceId.isEmpty()) ? null : jobs.get(instanceId);
            if (job == null) {
                String id = (instanceId == null || instanceId.isEmpty())
                        ? Long.toHexString(System.nanoTime()) + Integer.toHexString(hashCode())
                        : instanceId;
                job = new Job(id, sanitizeFileName(fileName));
                jobs.put(id, job);
            }
            job.touchedAt = System.currentTimeMillis();
            return job;
        }

        synchronized Job get(String instanceId) {
            purgeExpired();
            return (instanceId == null || instanceId.isEmpty()) ? null : jobs.get(instanceId);
        }

        private void purgeExpired() {
            long now = System.currentTimeMillis();
            jobs.entrySet().removeIf(e -> now - e.getValue().touchedAt > TTL_MILLIS);
        }

        private static String sanitizeFileName(String v) {
            if (v == null) {
                return "excel";
            }
            String s = v.trim();
            return s.isEmpty() ? "excel" : s;
        }

        static final class Job {
            final String id;
            final String fileName;
            final LinkedHashMap<String, Sheet> sheets = new LinkedHashMap<>();
            long touchedAt = System.currentTimeMillis();

            Job(String id, String fileName) {
                this.id = id;
                this.fileName = fileName;
            }

            Sheet sheet(String name) {
                return sheets.computeIfAbsent(name, Sheet::new);
            }
        }

        static final class Sheet {
            final String name;
            final List<List<String>> header = new ArrayList<>();
            final List<List<String>> rows = new ArrayList<>();

            Sheet(String name) {
                this.name = name;
            }
        }
    }

    // =============================================================================
    // 최소 XLSX(OOXML) 작성기 — 외부 라이브러리 없이 직접 만든다
    // =============================================================================

    /**
     * SpreadsheetML 워크북 생성기.
     *
     * <p>Apache POI 를 쓰려면 pom.xml 을 고쳐야 하는데 그건 담당 파일이 아니다. 다행히
     * 필요한 기능은 "문자열/숫자 셀만 있는 시트" 라서 OOXML 파트 몇 개를 직접 써서
     * {@link ZipOutputStream} 으로 묶으면 Excel/LibreOffice 가 그대로 연다.
     * 문자열은 sharedStrings 없이 {@code t="inlineStr"} 로 넣는다.
     */
    static final class XlsxWriter {

        private static final String NS_MAIN =
                "http://schemas.openxmlformats.org/spreadsheetml/2006/main";
        private static final String NS_REL_DOC =
                "http://schemas.openxmlformats.org/officeDocument/2006/relationships";
        private static final Pattern NUMBER = Pattern.compile("-?\\d+(\\.\\d+)?");

        private XlsxWriter() {
        }

        static byte[] write(ExportStore.Job job) {
            List<ExportStore.Sheet> sheets = new ArrayList<>(job.sheets.values());
            if (sheets.isEmpty()) {
                sheets.add(new ExportStore.Sheet("Sheet1"));
            }

            ByteArrayOutputStream out = new ByteArrayOutputStream(8192);
            try (ZipOutputStream zip = new ZipOutputStream(out, StandardCharsets.UTF_8)) {
                put(zip, "[Content_Types].xml", contentTypes(sheets.size()));
                put(zip, "_rels/.rels", rootRels());
                put(zip, "xl/workbook.xml", workbook(sheets));
                put(zip, "xl/_rels/workbook.xml.rels", workbookRels(sheets.size()));
                put(zip, "xl/styles.xml", styles());
                for (int i = 0; i < sheets.size(); i++) {
                    put(zip, "xl/worksheets/sheet" + (i + 1) + ".xml", sheet(sheets.get(i)));
                }
            } catch (IOException e) {
                // ByteArrayOutputStream 이라 실질적으로 발생하지 않는다.
                throw new IllegalStateException("xlsx 생성 실패", e);
            }
            return out.toByteArray();
        }

        private static void put(ZipOutputStream zip, String name, String content) throws IOException {
            ZipEntry entry = new ZipEntry(name);
            zip.putNextEntry(entry);
            byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
            zip.write(bytes, 0, bytes.length);
            zip.closeEntry();
        }

        private static String contentTypes(int sheetCount) {
            StringBuilder sb = new StringBuilder(512);
            sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
                    .append("<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">")
                    .append("<Default Extension=\"rels\" ContentType=")
                    .append("\"application/vnd.openxmlformats-package.relationships+xml\"/>")
                    .append("<Default Extension=\"xml\" ContentType=\"application/xml\"/>")
                    .append("<Override PartName=\"/xl/workbook.xml\" ContentType=")
                    .append("\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>")
                    .append("<Override PartName=\"/xl/styles.xml\" ContentType=")
                    .append("\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>");
            for (int i = 1; i <= sheetCount; i++) {
                sb.append("<Override PartName=\"/xl/worksheets/sheet").append(i)
                        .append(".xml\" ContentType=")
                        .append("\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>");
            }
            return sb.append("</Types>").toString();
        }

        private static String rootRels() {
            return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                    + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                    + "<Relationship Id=\"rId1\" Type=\"" + NS_REL_DOC + "/officeDocument\""
                    + " Target=\"xl/workbook.xml\"/></Relationships>";
        }

        private static String workbook(List<ExportStore.Sheet> sheets) {
            StringBuilder sb = new StringBuilder(256);
            sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
                    .append("<workbook xmlns=\"").append(NS_MAIN).append("\" xmlns:r=\"")
                    .append(NS_REL_DOC).append("\"><sheets>");
            for (int i = 0; i < sheets.size(); i++) {
                sb.append("<sheet name=\"").append(escape(sheets.get(i).name))
                        .append("\" sheetId=\"").append(i + 1)
                        .append("\" r:id=\"rId").append(i + 1).append("\"/>");
            }
            return sb.append("</sheets></workbook>").toString();
        }

        private static String workbookRels(int sheetCount) {
            StringBuilder sb = new StringBuilder(256);
            sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
                    .append("<Relationships xmlns=")
                    .append("\"http://schemas.openxmlformats.org/package/2006/relationships\">");
            for (int i = 1; i <= sheetCount; i++) {
                sb.append("<Relationship Id=\"rId").append(i).append("\" Type=\"")
                        .append(NS_REL_DOC).append("/worksheet\" Target=\"worksheets/sheet")
                        .append(i).append(".xml\"/>");
            }
            sb.append("<Relationship Id=\"rId").append(sheetCount + 1).append("\" Type=\"")
                    .append(NS_REL_DOC).append("/styles\" Target=\"styles.xml\"/>");
            return sb.append("</Relationships>").toString();
        }

        /** 0=본문, 1=머리글(굵게 + 회색 배경). */
        private static String styles() {
            return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                    + "<styleSheet xmlns=\"" + NS_MAIN + "\">"
                    + "<fonts count=\"2\">"
                    + "<font><sz val=\"11\"/><name val=\"Malgun Gothic\"/></font>"
                    + "<font><b/><sz val=\"11\"/><name val=\"Malgun Gothic\"/></font>"
                    + "</fonts>"
                    + "<fills count=\"3\">"
                    + "<fill><patternFill patternType=\"none\"/></fill>"
                    + "<fill><patternFill patternType=\"gray125\"/></fill>"
                    + "<fill><patternFill patternType=\"solid\">"
                    + "<fgColor rgb=\"FFEFEFEF\"/><bgColor indexed=\"64\"/></patternFill></fill>"
                    + "</fills>"
                    + "<borders count=\"1\"><border><left/><right/><top/><bottom/><diagonal/></border></borders>"
                    + "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/>"
                    + "</cellStyleXfs>"
                    + "<cellXfs count=\"2\">"
                    + "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>"
                    + "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"2\" borderId=\"0\" xfId=\"0\""
                    + " applyFont=\"1\" applyFill=\"1\"/>"
                    + "</cellXfs>"
                    + "<cellStyles count=\"1\">"
                    + "<cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles>"
                    + "</styleSheet>";
        }

        private static String sheet(ExportStore.Sheet sheet) {
            StringBuilder sb = new StringBuilder(4096);
            sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
                    .append("<worksheet xmlns=\"").append(NS_MAIN).append("\"><sheetData>");
            int rowNum = 1;
            for (List<String> header : sheet.header) {
                appendRow(sb, rowNum++, header, 1);
            }
            for (List<String> row : sheet.rows) {
                appendRow(sb, rowNum++, row, 0);
            }
            return sb.append("</sheetData></worksheet>").toString();
        }

        private static void appendRow(StringBuilder sb, int rowNum, List<String> values, int styleId) {
            sb.append("<row r=\"").append(rowNum).append("\">");
            for (int c = 0; c < values.size(); c++) {
                String value = values.get(c);
                if (value == null || value.isEmpty()) {
                    continue;   // 빈 셀은 아예 쓰지 않는다.
                }
                String ref = columnName(c) + rowNum;
                sb.append("<c r=\"").append(ref).append('"');
                if (styleId > 0) {
                    sb.append(" s=\"").append(styleId).append('"');
                }
                if (NUMBER.matcher(value).matches() && value.length() < 16) {
                    sb.append("><v>").append(value).append("</v></c>");
                } else {
                    sb.append(" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
                            .append(escape(value)).append("</t></is></c>");
                }
            }
            sb.append("</row>");
        }

        /** 0 → A, 25 → Z, 26 → AA … */
        static String columnName(int index) {
            StringBuilder sb = new StringBuilder(3);
            int n = index;
            while (n >= 0) {
                sb.insert(0, (char) ('A' + (n % 26)));
                n = n / 26 - 1;
            }
            return sb.toString();
        }

        /** 워크시트 이름 제약: 31자 이하, {@code : \ / ? * [ ]} 금지. */
        static String safeSheetName(String raw) {
            StringBuilder sb = new StringBuilder(31);
            for (int i = 0; i < raw.length() && sb.length() < 31; i++) {
                char c = raw.charAt(i);
                if (c == ':' || c == '\\' || c == '/' || c == '?' || c == '*'
                        || c == '[' || c == ']' || c < 0x20) {
                    sb.append('_');
                } else {
                    sb.append(c);
                }
            }
            String name = sb.toString().trim();
            return name.isEmpty() ? "Sheet1" : name;
        }

        /** XML 텍스트 이스케이프 + XML 1.0 에서 금지된 제어문자 제거. */
        private static String escape(String v) {
            StringBuilder sb = new StringBuilder(v.length() + 16);
            for (int i = 0; i < v.length(); i++) {
                char c = v.charAt(i);
                switch (c) {
                    case '&':  sb.append("&amp;");  break;
                    case '<':  sb.append("&lt;");   break;
                    case '>':  sb.append("&gt;");   break;
                    case '"':  sb.append("&quot;"); break;
                    case '\'': sb.append("&apos;"); break;
                    default:
                        if (c == '\t' || c == '\n' || c == '\r' || c >= 0x20) {
                            sb.append(c);
                        }
                }
            }
            return sb.toString();
        }
    }
}
