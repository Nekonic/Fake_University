package kr.ac.woosuk.nwas.controller;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import com.fasterxml.jackson.core.json.JsonReadFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;

import kr.ac.woosuk.nwas.nexacro.NexacroDataset;
import kr.ac.woosuk.nwas.nexacro.NexacroResponse;
import kr.ac.woosuk.nwas.nexacro.NexacroXmlReader;
import kr.ac.woosuk.nwas.nexacro.NexacroXmlWriter;
import kr.ac.woosuk.nwas.service.NxServiceRegistry;

/**
 * {@code /nx/**} — Nexacro ComService 범용 디스패처.
 *
 * <p>화면 코드가 {@code sController: ComService.$.CONTROLLER}("ComServiceAction") 로 호출하면
 * 전용 {@code .do} 대신 여기로 온다. 전체 65개 화면 중 55개가 이 경로를 쓴다.
 *
 * <h3>와이어 포맷 (ComService.getComActionInfo 실측)</h3>
 * <pre>{@code
 * POST /nx/doAction.do
 * Content-Type: text/xml          ← charset 파라미터 없음. 본문은 UTF-8
 * X-Requested-With: XMLHttpRequest
 *
 * <?xml version="1.0" encoding="UTF-8"?>
 * <Root xmlns="http://www.nexacroplatform.com/platform/dataset">
 *   <Parameters>
 *     <Parameter id="_NEXA_SVC_0_">%7B%22svcId%22%3A...%7D</Parameter>
 *     <Parameter id="_NEXA_SVC_1_">...</Parameter>
 *     <Parameter id="__PRGM_ID__">6161</Parameter>
 *     <Parameter id="__PRGM_URL__">hak/ccr::stdCcrSTlsnReqList.xfdl</Parameter>
 *   </Parameters>
 *   <Dataset id="ds_list_0"> … </Dataset>      ← inds 가 있을 때만
 * </Root>
 * }</pre>
 *
 * <p>{@code _NEXA_SVC_{n}_} 값은 <b>encodeURIComponent 된 JSON 문자열 1개</b>이고 키 순서는 고정이다:
 * {@code svcId, action, nameSpace, sqlId, [inds], [outds], args, [validSql], [outKey],
 * [subSvcList], menuSeq, isPrivacy}. 서비스 1건 = Parameter 1개이며 인덱스 순서대로 처리한다.
 *
 * <h3>절대 지켜야 하는 것 3가지</h3>
 * <ol>
 *   <li><b>응답 Dataset 의 id 는 요청 JSON 의 {@code outds} 값 그대로.</b>
 *       클라이언트 {@code __deserializeXMLFromStr} 이 outds 문자열의 우변으로만 매칭하고,
 *       매칭되지 않는 Dataset 은 <b>조용히 버린다</b> → 화면이 빈 채로 남는다.</li>
 *   <li><b>{@code doAction.do} 는 세션 필수(-9999), {@code doActionByNotLogin.do} 는 세션 불필요.</b>
 *       후자는 {@code gds_menu.chkSessionAt=='N'} 인 메뉴 전용 경로이며
 *       여기서 -9999 를 내면 클라이언트가 {@code main/logout.do} → 로그인 화면 → 재진입 루프를 돈다.</li>
 *   <li><b>{@code <Parameters>} 에 ErrorCode/ErrorMsg 외의 값을 넣지 않는다.</b>
 *       클라이언트가 그 밖의 Parameter 를 폼 속성 / {@code gv_*} 전역 / environment 변수에
 *       그대로 대입하기 때문이다(원본 결함).</li>
 * </ol>
 *
 * @see NxServiceRegistry (nameSpace, sqlId) → 핸들러 매핑
 */
@Controller
public class NxDispatchController {

    private static final Logger log = LoggerFactory.getLogger(NxDispatchController.class);

    /** ComService.$.SVC_PREFIX. */
    private static final String SVC_PREFIX = "_NEXA_SVC_";
    /** ComService.$.REQUEST_PROGRAM_ID_KEY / REQUEST_PROGRAM_URL_KEY. */
    private static final String PRGM_ID = "__PRGM_ID__";
    private static final String PRGM_URL = "__PRGM_URL__";

    /** {@code _NEXA_SVC_{n}_} 에서 n 을 뽑는다. */
    private static final Pattern SVC_INDEX = Pattern.compile("^_NEXA_SVC_(\\d+)_$");

    /**
     * 관대한 JSON 파서.
     *
     * <p>원본 {@code getComActionInfo} 는 args 값을 <b>이스케이프 없이</b> 문자열 연결로 JSON 을 만든다.
     * 값에 {@code "} 가 섞이면 문법이 깨지고, 중복 키가 생기면 뒤에 온 것이 이긴다.
     * Jackson 의 기본 동작(마지막 키 우선)이 브라우저 JSON 파서와 같으므로 그대로 둔다.
     * — CTF: 원본 동작 그대로 (args JSON 인젝션 구조를 재현만 하고 고치지 않는다)
     */
    private static final ObjectMapper JSON = JsonMapper.builder()
            .enable(JsonReadFeature.ALLOW_SINGLE_QUOTES)
            .enable(JsonReadFeature.ALLOW_UNQUOTED_FIELD_NAMES)
            .enable(JsonReadFeature.ALLOW_TRAILING_COMMA)
            .enable(JsonReadFeature.ALLOW_UNESCAPED_CONTROL_CHARS)
            .build();

    /** {@code gfn_uploadBlob} 이 미리 거르는 확장자. 서버도 같은 목록을 본다. */
    private static final List<String> BLOB_EXTENSIONS =
            Collections.unmodifiableList(java.util.Arrays.asList("jpg", "jpeg", "gif", "png", "bmp"));

    /** 업로드 본문을 버릴 때 한 번에 읽는 크기. */
    private static final int DRAIN_CHUNK = 8192;

    private final NxServiceRegistry registry;

    public NxDispatchController(NxServiceRegistry registry) {
        this.registry = registry;
    }

    // =================================================================== doAction

    /**
     * 세션 필수 범용 디스패처.
     *
     * <p>메서드는 사실상 항상 POST 다({@code __PRGM_ID__} 가 늘 붙으므로 TransactionItem 이 POST 를 고른다).
     * 그래도 GET 을 함께 받아 두면 405 로 인한 {@code -9998} 오탐을 피할 수 있다.
     */
    @RequestMapping(value = "/nx/doAction.do", method = {RequestMethod.POST, RequestMethod.GET})
    @ResponseBody
    public ResponseEntity<String> doAction(HttpServletRequest request) {
        if (!LoginController.isLoggedIn(request)) {
            // 기존 컨트롤러 관례와 동일. 클라이언트가 alert 후 main/logout.do 를 부른다.
            return NexacroXmlWriter.toEntity(NexacroResponse.sessionExpired(null));
        }
        return handle(request, LoginController.loginId(request), "nx/doAction.do");
    }

    /**
     * 세션 불필요 디스패처. {@code gds_menu.chkSessionAt} 이 정확히 {@code "N"} 인 메뉴에서만 여기로 온다.
     *
     * <p>요청/응답 포맷은 {@code doAction.do} 와 100% 동일하다. 차이는 <b>세션 검사를 하지 않는 것</b>뿐이며,
     * 이 구분이 원본 설계다. 여기서 {@code -9999} 를 반환하면 안 된다 — 비로그인 사용자에게
     * 로그아웃→로그인→재진입 루프가 걸린다.
     */
    @RequestMapping(value = "/nx/doActionByNotLogin.do",
            method = {RequestMethod.POST, RequestMethod.GET})
    @ResponseBody
    public ResponseEntity<String> doActionByNotLogin(HttpServletRequest request) {
        // 세션이 있으면 사용자 정보를 쓰고, 없으면 null 로 진행한다(검사하지 않는다).
        return handle(request, LoginController.loginId(request), "nx/doActionByNotLogin.do");
    }

    // =================================================================== 공통 처리

    private ResponseEntity<String> handle(HttpServletRequest request, String loginId, String path) {
        String body = MainController.readBody(request);

        Map<String, String> params;
        Map<String, List<Map<String, String>>> inputs;
        Map<String, List<String>> rowTypes;
        try {
            params = NexacroXmlReader.readParameters(body);
            inputs = NexacroXmlReader.read(body);
            rowTypes = NexacroXmlReader.readRowTypes(body);
        } catch (IllegalArgumentException e) {
            // 깨진 XML / DOCTYPE. 원본 서버가 프로토콜 오류에 쓰는 -1 로 답한다.
            log.debug("{} 본문 파싱 실패: {}", path, e.getMessage());
            return NexacroXmlWriter.toEntity(
                    NexacroResponse.error(NexacroResponse.ERROR_PROTOCOL,
                            "invalid nexacro communication format"));
        }

        List<String> svcParamIds = svcParameterIds(params);
        if (svcParamIds.isEmpty()) {
            // 서비스가 하나도 없는 요청. 오류로 만들 이유가 없다.
            log.debug("{} : _NEXA_SVC_ 파라미터 없음 (prgmId={})", path, params.get(PRGM_ID));
            return NexacroXmlWriter.toEntity(NexacroResponse.ok());
        }

        String prgmId = decode(params.get(PRGM_ID));
        String prgmUrl = decode(params.get(PRGM_URL));

        // 수강신청 세션 장바구니 스냅샷. 레지스트리에는 요청/세션이 없으므로 여기서 넣어 준다.
        List<NxServiceRegistry.Enrolled> enrollments = sugangEnrollments(request);

        NexacroResponse res = NexacroResponse.ok();
        int parsed = 0;
        int failed = 0;

        for (String paramId : svcParamIds) {
            NxServiceRegistry.Svc svc = parseSvc(paramId, params.get(paramId));
            if (svc == null) {
                failed++;
                continue;
            }
            parsed++;

            svc.setLoginId(loginId);
            svc.setEnrollments(enrollments);
            bindInputDataset(svc, inputs, rowTypes);
            if (svc.getMenuSeq().isEmpty()) {
                svc.setMenuSeq(prgmId);
            }
            if (svc.isPrivacy()) {
                // 원본은 개인정보 조회 감사로그를 남겼다. 복제본에는 저장소가 없으므로 로그만 남긴다.
                log.info("개인정보 조회 요청: {} (menuSeq={}, url={}, user={})",
                        svc, svc.getMenuSeq(), prgmUrl, loginId);
            }

            NxServiceRegistry.Result result = registry.dispatch(svc);

            if (result.isError()) {
                // ErrorCode < 0 이면 클라이언트가 데이터셋을 아예 로드하지 않는다(datasetloadtype=onsuccess).
                // 부분 성공을 실어봐야 버려지므로 즉시 오류 응답으로 끝낸다.
                log.debug("{} 업무 오류 {} : {}", path, result.getErrorCode(), svc);
                return NexacroXmlWriter.toEntity(
                        NexacroResponse.error(result.getErrorCode(), result.getErrorMsg()));
            }

            for (NexacroDataset ds : result.getDatasets()) {
                res.add(ds);
            }
        }

        if (parsed == 0) {
            log.warn("{} : _NEXA_SVC_ {}건을 모두 해석하지 못했다 (prgmUrl={})", path, failed, prgmUrl);
            return NexacroXmlWriter.toEntity(
                    NexacroResponse.error(NexacroResponse.ERROR_PROTOCOL,
                            "invalid nexacro communication format"));
        }
        if (failed > 0) {
            log.warn("{} : {}건 중 {}건 해석 실패 — 나머지만 처리 (prgmUrl={})",
                    path, parsed + failed, failed, prgmUrl);
        }
        return NexacroXmlWriter.toEntity(res);
    }

    /**
     * 수강신청 화면({@link SugangController})의 세션 장바구니를 레지스트리가 읽을 수 있는 모양으로 옮긴다.
     *
     * <p>수강신청조회({@code stdCcrSTlsnReqList}) 는 이 디스패처를 타는데, 예전에는
     * 자기만의 {@code R{sbCd}{divclsCd}} 목록을 따로 만들어 써서 같은 학생인데도 수강신청 화면과
     * 다른 과목이 나왔다. 이제 두 화면이 같은 장바구니를 본다.
     *
     * <p>세션을 <b>새로 만들지 않는다</b>({@code getSession(false)}). 장바구니가 아직 없으면 빈
     * 목록을 주고, 레지스트리가 수강신청 화면과 같은 시드로 대체한다.
     */
    private static List<NxServiceRegistry.Enrolled> sugangEnrollments(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return Collections.emptyList();
        }
        Object v = session.getAttribute(SugangController.SESSION_CART);
        if (!(v instanceof SugangController.SugangCart)) {
            return Collections.emptyList();
        }
        Map<String, SugangController.Enrollment> basket =
                ((SugangController.SugangCart) v).regular;
        List<NxServiceRegistry.Enrolled> out = new ArrayList<>(basket.size());
        for (Map.Entry<String, SugangController.Enrollment> en : basket.entrySet()) {
            out.add(new NxServiceRegistry.Enrolled(
                    en.getKey(), en.getValue().refKey, en.getValue().reTlsnNm));
        }
        return out;
    }

    /** {@code _NEXA_SVC_{n}_} 파라미터 id 를 n 오름차순으로. n 이 없는 변형은 뒤에 원래 순서로 붙인다. */
    private static List<String> svcParameterIds(Map<String, String> params) {
        List<String> indexed = new ArrayList<>();
        List<String> odd = new ArrayList<>();
        for (String id : params.keySet()) {
            if (id == null || !id.startsWith(SVC_PREFIX)) {
                continue;
            }
            if (SVC_INDEX.matcher(id).matches()) {
                indexed.add(id);
            } else {
                odd.add(id);
            }
        }
        indexed.sort((a, b) -> Integer.compare(svcIndex(a), svcIndex(b)));
        indexed.addAll(odd);
        return indexed;
    }

    private static int svcIndex(String id) {
        Matcher m = SVC_INDEX.matcher(id);
        if (!m.matches()) {
            return Integer.MAX_VALUE;
        }
        try {
            return Integer.parseInt(m.group(1));
        } catch (NumberFormatException e) {
            return Integer.MAX_VALUE;
        }
    }

    /**
     * {@code _NEXA_SVC_{n}_} 값 → {@link NxServiceRegistry.Svc}.
     *
     * <p>값은 {@code encodeURIComponent} 된 JSON 이다. {@code encodeURIComponent} 는 공백을
     * {@code %20} 으로만 내보내므로 {@code +} 를 공백으로 되돌리면 안 된다
     * → {@code URLDecoder} 대신 {@link NexacroXmlReader#decodePercent}.
     *
     * @return 해석 실패 시 null
     */
    private static NxServiceRegistry.Svc parseSvc(String paramId, String rawValue) {
        if (rawValue == null) {
            return null;
        }
        String json = decode(NexacroXmlReader.stripQuote(rawValue)).trim();
        if (json.isEmpty()) {
            return null;
        }

        NxServiceRegistry.Svc svc = new NxServiceRegistry.Svc().setSvcId(paramId);

        JsonNode node;
        try {
            node = JSON.readTree(json);
        } catch (IOException | RuntimeException e) {
            // CTF: 원본 동작 그대로 — args 값이 이스케이프되지 않아 JSON 이 깨질 수 있다.
            // 원본 서버가 어떻게 복구했는지는 알 수 없으므로, 여기서는 최상위 문자열 키만
            // 정규식으로 긁어 최대한 화면을 살린다(중복 키는 마지막 것이 이긴다 — JSON 파서와 동일).
            log.debug("{} JSON 파싱 실패, 정규식 복구 시도: {}", paramId, e.getMessage());
            return recoverSvc(svc, json);
        }
        if (node == null || !node.isObject()) {
            return recoverSvc(svc, json);
        }

        svc.setSvcId(text(node, "svcId", paramId))
                .setAction(text(node, "action", ""))
                .setNameSpace(text(node, "nameSpace", ""))
                .setSqlId(text(node, "sqlId", ""))
                .setInds(text(node, "inds", ""))
                .setOutds(text(node, "outds", ""))
                .setOutKey(text(node, "outKey", ""))
                .setMenuSeq(text(node, "menuSeq", ""))
                .setPrivacy("true".equalsIgnoreCase(text(node, "isPrivacy", "false")));

        JsonNode args = node.get("args");
        if (args != null && args.isObject()) {
            for (Iterator<Map.Entry<String, JsonNode>> it = args.fields(); it.hasNext(); ) {
                Map.Entry<String, JsonNode> e = it.next();
                JsonNode v = e.getValue();
                svc.putArg(e.getKey(), (v == null || v.isNull()) ? null : v.asText());
            }
        }

        JsonNode valid = node.get("validSql");
        if (valid != null && valid.isObject()) {
            for (Iterator<Map.Entry<String, JsonNode>> it = valid.fields(); it.hasNext(); ) {
                Map.Entry<String, JsonNode> e = it.next();
                JsonNode v = e.getValue();
                svc.putValidSql(e.getKey(), (v == null || v.isNull()) ? null : v.asText());
            }
        }

        // subSvcList 는 이 앱의 화면 65종 어디에서도 쓰이지 않는 죽은 코드다
        // (ComService.js 정의부에만 존재). 게다가 parentDsColumns 가 빈 배열이면 JSON 문법이
        // 깨지고, 자식 inDataset 이름을 부모 인덱스로 만들어 충돌한다.
        // CTF: 원본 동작 그대로 — 고치지 않고, 여기서는 존재 사실만 기록한다.
        if (node.has("subSvcList")) {
            log.debug("{} subSvcList 무시(원본에서도 미사용): {}", paramId, node.get("subSvcList"));
        }

        return svc;
    }

    /** 깨진 JSON 에서 최상위 문자열 키만 긁어낸다. 아무것도 못 찾으면 null. */
    private static NxServiceRegistry.Svc recoverSvc(NxServiceRegistry.Svc svc, String json) {
        String action = lastJsonString(json, "action");
        String nameSpace = lastJsonString(json, "nameSpace");
        String sqlId = lastJsonString(json, "sqlId");
        String outds = lastJsonString(json, "outds");
        if (action == null && nameSpace == null && sqlId == null && outds == null) {
            return null;
        }
        svc.setAction(action)
                .setNameSpace(nameSpace)
                .setSqlId(sqlId)
                .setInds(lastJsonString(json, "inds"))
                .setOutds(outds)
                .setOutKey(lastJsonString(json, "outKey"))
                .setMenuSeq(lastJsonString(json, "menuSeq"))
                .setPrivacy("true".equalsIgnoreCase(nvl(lastJsonString(json, "isPrivacy"))));
        return svc;
    }

    /** {@code "key":"value"} 의 <b>마지막</b> 매칭 값. 중복 키는 뒤가 이긴다(브라우저 JSON 파서와 동일). */
    private static String lastJsonString(String json, String key) {
        Pattern p = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"");
        Matcher m = p.matcher(json);
        String found = null;
        while (m.find()) {
            found = m.group(1);
        }
        return (found == null) ? null : unescapeJsonString(found);
    }

    private static String unescapeJsonString(String v) {
        if (v.indexOf('\\') < 0) {
            return v;
        }
        StringBuilder sb = new StringBuilder(v.length());
        for (int i = 0; i < v.length(); i++) {
            char c = v.charAt(i);
            if (c == '\\' && i + 1 < v.length()) {
                char n = v.charAt(++i);
                switch (n) {
                    case 'n': sb.append('\n'); break;
                    case 'r': sb.append('\r'); break;
                    case 't': sb.append('\t'); break;
                    case 'b': sb.append('\b'); break;
                    case 'f': sb.append('\f'); break;
                    default:  sb.append(n);    break;
                }
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    /**
     * JSON 의 {@code inds} 이름으로 입력 데이터셋을 찾아 붙인다.
     *
     * <p><b>와이어의 Dataset id 는 {@code {로컬DS명}_{svcList인덱스}} 다</b>(예: {@code ds_list_0}).
     * 화면의 로컬 이름({@code ds_list})으로 찾으면 절대 맞지 않는다.
     */
    private static void bindInputDataset(NxServiceRegistry.Svc svc,
                                         Map<String, List<Map<String, String>>> inputs,
                                         Map<String, List<String>> rowTypes) {
        String inds = svc.getInds();
        if (inds.isEmpty()) {
            return;
        }
        List<Map<String, String>> rows = inputs.get(inds);
        if (rows == null) {
            log.debug("입력 데이터셋 미도착: inds={} (도착한 id={})", inds, inputs.keySet());
            return;
        }
        svc.setInputRows(rows);
        List<String> types = rowTypes.get(inds);
        if (types != null) {
            svc.setInputRowTypes(types);
        }
    }

    // =================================================================== callAjax

    /**
     * 서버사이드 HTTP 프록시.
     *
     * <p>요청 파라미터는 {@code <Parameter id="ajax">} 하나뿐이며 값은
     * {@code encodeURIComponent} 된 JSON({@code {url, data, headers, type, …}}) 이다
     * ({@code data}/{@code headers} 는 그 안에서 한 번 더 인코딩되어 있다).
     *
     * <p>응답은 Dataset 이 아니라 <b>ErrorMsg 문자열</b>에 실린다. 클라이언트 콜백이
     * {@code errorMsg} 앞뒤 한 글자를 잘라내고 {@code reponseCode=} / {@code responseStr=} 를
     * {@code indexOf} 로 찾으므로 형식이 강제된다(오타 {@code reponseCode} 포함, 첫 쉼표가 구분자):
     * <pre>{@code {reponseCode=200, responseStr=<원문 바디>}}</pre>
     *
     * <p>세션 필수다. {@code nx/*} 중 세션을 보지 않는 것은 설계상 비인증 전용인
     * {@code doActionByNotLogin.do} 하나뿐이며, 나머지와 마찬가지로 미인증이면 {@code -9999} 다.
     *
     * <p>CTF: 원본 동작 그대로 — {@code url} 을 클라이언트가 정하는 SSRF 구조다.
     * 다만 이 복제본은 <b>실제 아웃바운드 요청을 하지 않는다</b>(외부 네트워크 금지).
     * 요청된 URL 은 로그에만 남기고 고정 픽스처 본문을 돌려준다.
     * 이 앱의 화면 65종 중 {@code ComService.ajax} 를 부르는 곳은 하나도 없다(런타임 라이브러리 전용).
     */
    @RequestMapping(value = "/nx/callAjax.do", method = {RequestMethod.POST, RequestMethod.GET})
    @ResponseBody
    public ResponseEntity<String> callAjax(HttpServletRequest request) {
        if (!LoginController.isLoggedIn(request)) {
            // doActionByNotLogin.do 를 뺀 나머지 nx/* 와 동일한 관례(-9999).
            return NexacroXmlWriter.toEntity(NexacroResponse.sessionExpired(null));
        }

        String requestedUrl = "";
        try {
            Map<String, String> params =
                    NexacroXmlReader.readParameters(MainController.readBody(request));
            String ajax = decode(NexacroXmlReader.stripQuote(nvl(params.get("ajax"))));
            if (!ajax.isEmpty()) {
                JsonNode node = JSON.readTree(ajax);
                if (node != null && node.isObject()) {
                    requestedUrl = text(node, "url", "");
                }
            }
        } catch (IOException | RuntimeException e) {
            // IllegalArgumentException(깨진 XML / DOCTYPE) 도 RuntimeException 으로 함께 잡힌다.
            log.debug("callAjax 요청 해석 실패: {}", e.getMessage());
        }

        // 아웃바운드 호출은 하지 않는다. 요청 URL 은 감사 목적의 로그로만 남긴다.
        log.info("callAjax 프록시 요청(실제 호출하지 않음): url={} user={}",
                requestedUrl, LoginController.loginId(request));

        String proxied = "{\"result\":\"ok\",\"proxied\":false}";
        return NexacroXmlWriter.toEntity(NexacroResponse.ok()
                .setErrorMsg("{reponseCode=200, responseStr=" + proxied + "}"));
    }

    // =================================================================== uploadBlob

    /**
     * BLOB(이미지) 업로드.
     *
     * <p>{@code doAction} 을 타지 않는다 — {@code nexacro.ExtFileUpload} 가 직접 XHR POST 로
     * {@code multipart/form-data} 를 보내며, 파라미터는 <b>쿼리스트링</b>으로만 온다.
     * 파일 파트의 필드명은 고정 {@code file} 이 아니라 <b>파일명 그 자체</b>다.
     *
     * <p>성공 조건은 HTTP 200 + <b>비어 있지 않은</b> Nexacro XML 본문이다.
     * 본문이 비면 클라이언트가 {@code errorcode 9901 "response data is empty!"} 로 실패 처리한다.
     * {@code gfn_uploadBlob} 의 onsuccess 는 errorcode 를 보지 않고, 원본명/저장명 모두
     * 클라이언트가 이미 들고 있으므로 서버가 되돌려줄 값도 없다.
     *
     * <p>파일은 <b>저장하지 않는다</b>. {@code nameSpace}/{@code sqlId}/{@code blobKey} 는 전부
     * 클라이언트가 정한 문자열이며 원본은 검증하지 않는다. 이 값들을 파일시스템 경로에
     * 이어붙이면 원본에 없던 경로 탈출을 <b>새로 심는 것</b>이 되므로, 본문은 읽어서 버린다.
     */
    @RequestMapping(value = "/nx/uploadBlob.do", method = RequestMethod.POST)
    @ResponseBody
    public ResponseEntity<String> uploadBlob(
            HttpServletRequest request,
            @RequestParam(name = "blobKey", required = false, defaultValue = "") String blobKey,
            @RequestParam(name = "nameSpace", required = false, defaultValue = "") String nameSpace,
            @RequestParam(name = "sqlId", required = false, defaultValue = "") String sqlId,
            @RequestParam(name = "fileName", required = false, defaultValue = "") String fileName) {

        long bytes = drain(request);

        if (!LoginController.isLoggedIn(request)) {
            return NexacroXmlWriter.toEntity(NexacroResponse.sessionExpired(null));
        }

        if (!fileName.isEmpty() && !hasAllowedExtension(fileName)) {
            // 클라이언트도 같은 화이트리스트로 거른다(gfn_uploadBlob). 서버에서도 한 번 더 본다.
            log.debug("허용되지 않은 확장자: {}", fileName);
            return NexacroXmlWriter.toEntity(NexacroResponse.error(
                    NexacroResponse.ERROR_PROTOCOL, "허용되지 않은 파일 형식입니다."));
        }

        // CTF: nameSpace/sqlId 가 클라이언트에서 그대로 오는 구조 — 원본 설계 그대로.
        // 값을 어떤 경로/쿼리에도 이어붙이지 않고 로그로만 남긴다.
        log.debug("uploadBlob(저장하지 않음): blobKey={} nameSpace={} sqlId={} fileName={} bytes={}",
                blobKey, nameSpace, sqlId, fileName, bytes);

        return NexacroXmlWriter.toEntity(NexacroResponse.ok());
    }

    private static boolean hasAllowedExtension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        if (dot < 0 || dot == fileName.length() - 1) {
            return false;
        }
        return BLOB_EXTENSIONS.contains(fileName.substring(dot + 1).toLowerCase(Locale.ROOT));
    }

    /** 업로드 본문을 읽어서 버린다(보관하지 않는다). 읽은 바이트 수만 돌려준다. */
    private static long drain(HttpServletRequest request) {
        long total = 0;
        byte[] buf = new byte[DRAIN_CHUNK];
        try (InputStream in = request.getInputStream()) {
            int n;
            while ((n = in.read(buf)) > 0) {
                total += n;
            }
        } catch (IOException e) {
            log.debug("업로드 본문 읽기 중단: {}", e.getMessage());
        }
        return total;
    }

    // =================================================================== 내부 헬퍼

    /**
     * {@code encodeURIComponent} 를 되돌린다.
     * {@code +} 는 진짜 {@code +} 이므로 공백으로 바꾸지 않는다.
     */
    private static String decode(String v) {
        return nvl(NexacroXmlReader.decodePercent(v));
    }

    private static String text(JsonNode node, String field, String fallback) {
        JsonNode v = node.get(field);
        if (v == null || v.isNull()) {
            return fallback;
        }
        return v.isValueNode() ? v.asText() : v.toString();
    }

    private static String nvl(String v) {
        return (v == null) ? "" : v;
    }
}
