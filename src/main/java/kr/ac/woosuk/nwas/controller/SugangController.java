package kr.ac.woosuk.nwas.controller;

import java.io.Serializable;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseBody;

import kr.ac.woosuk.nwas.data.CourseCatalog;
import kr.ac.woosuk.nwas.data.SugangFixtures;
import kr.ac.woosuk.nwas.data.SugangFixtures.Course;
import kr.ac.woosuk.nwas.data.SugangFixtures.SmCourse;
import kr.ac.woosuk.nwas.nexacro.NexacroDataset;
import kr.ac.woosuk.nwas.nexacro.NexacroResponse;
import kr.ac.woosuk.nwas.nexacro.NexacroXmlWriter;

/**
 * 수강신청 계열(hak/ccr) 전용 컨트롤러 — 22개 엔드포인트.
 *
 * <pre>
 *   sugang/checkSugangNetfunnel.do
 *   extCcrCTlsnReqForStud/{getInitInfo,getTlsnReqList,getOpenList,registCourse,deleteCourse}.do
 *                                                                                   수강신청
 *   extCcrCTlsnReqRsrvStud/{getInitInfo,getTlsnReqList,getOpenList,registCourse,deleteCourse}.do
 *                                                                                   예비수강신청
 *   extCcrCTlsnReqForSmApp/{getInitInfo,getOpenList,getReqList,registCourse,deleteCourse}.do
 *                                                                                   계절학기 수요조사
 *   extCcrCTlsnReqStudList/{getInitInfo,getOpenList}.do      정규학기 개설과목조회
 *   extCcrCTlsnReqStudSmList/{getInitInfo,getOpenList}.do    계절학기 개설과목조회
 *   ExtCsrShregAdd/{extCsrStudInfoList,uploadImage}.do       학적정보 공용 서브폼(hak/csr)
 * </pre>
 *
 * <h3>개설과목 목록</h3>
 * 탭 서브폼 22개가 전부 {@code <화면>/getOpenList.do} 하나를 부르고 {@code searchDiv} 로만
 * 구분한다(001 전공 / 010 교양필수 / 011 교양선택 / 020 교직 / 030 자유선택 / 090 예비수강내역).
 * 스키마와 필터는 {@link CourseCatalog} 에 있고, 과목 표는
 * {@link SugangFixtures#courses()} <b>하나만</b> 쓴다 — 목록에서 읽은 REF_KEY 를
 * 그대로 {@code registCourse.do} 에 넘기면 신청된다.
 *
 * <h3>전송 규약</h3>
 * 이 계열은 {@code sController} 가 전부 전용 {@code .do} 경로다(ComServiceAction 경유가 아니다).
 * 따라서 입력은 {@code <Parameters>} 뿐이고 {@code <Dataset>} 은 절대 오지 않는다.
 * {@code ComService.doAction} 이 값의 <b>공백만</b> {@code %20} 으로 바꾸고 화면 코드가 값을
 * 작은따옴표로 감싸므로 {@link MainController#args(HttpServletRequest)} 의 decodePercent +
 * stripQuote 조합을 그대로 쓴다. 모든 요청에는 {@code __PRGM_ID__} / {@code __PRGM_URL__} /
 * {@code __CHK_SESSION__} 3개가 자동으로 붙는다.
 *
 * <h3>오류 전달의 2단 구조</h3>
 * <ul>
 *   <li>미인증 → <b>ErrorCode -9999</b>. 클라이언트가 alert 후 {@code main/logout.do} 를 부르고
 *       로그인 화면으로 나간다(기존 MainController/PortletController 관례와 동일).</li>
 *   <li>업무 오류 → <b>ErrorCode 0 + ds_result.code != 0 + ds_result.msg</b>.
 *       ErrorCode 를 음수로 내면 {@code datasetloadtype="onsuccess"} 때문에 ds_result 자체가
 *       로드되지 않아 화면이 아무 말도 못 한다.</li>
 * </ul>
 *
 * <h3>신청 내역의 저장소</h3>
 * DB 가 없으므로 <b>세션 스코프 인메모리 장바구니</b>({@link SugangCart})에 담는다.
 * 신청하면 목록에 뜨고 취소하면 빠진다. 로그아웃/세션 만료와 함께 사라진다.
 *
 * <h3>원본 결함(재현만 하고 고치지 않는다)</h3>
 * <ul>
 *   <li>매크로 방지 캡차는 100% 클라이언트 검증이고 {@code registCourse.do} 요청에
 *       캡차 값이 아예 실리지 않는다 → 서버는 통과 여부를 알 방법이 없다.</li>
 *   <li>NetFunnel 대기열 파라미터({@code netfunnelActionId}/{@code netfunnelKey})는
 *       개발 환경에서 항상 리터럴 {@code "EMPTY"} 로 온다. 원본도 검증하지 않는다.</li>
 *   <li>수강취소 불가 과목(SB_CD {@code 900113506@@@@@@@@@})은 클라이언트가 문자열 비교로만
 *       막는다 → 서버 직접 호출로는 취소된다.</li>
 *   <li>화면 진입 권한({@code userDivRcd == "CC00501"})도 전부 클라이언트 검사다.</li>
 * </ul>
 */
@Controller
public class SugangController {

    private static final Logger log = LoggerFactory.getLogger(SugangController.class);

    /** 세션 장바구니 애트리뷰트 키. */
    static final String SESSION_CART = "NWAS_SUGANG_CART";

    // ds_result.code — 0 만 성공이고 나머지는 msg 가 그대로 alert 된다.
    private static final int CODE_OK = 0;
    private static final int CODE_NOT_FOUND = -1;
    private static final int CODE_DUPLICATE = -2;
    private static final int CODE_CAPACITY = -3;
    private static final int CODE_CONFLICT = -4;
    private static final int CODE_OVER_PNT = -5;
    private static final int CODE_CLOSED = -6;
    private static final int CODE_LIMIT = -7;
    // 주의: -9 는 쓰지 마라. extCcrCTlsnReqStudList 가 -9 를 "조용히 return" 으로 해석한다.

    private final SugangFixtures fixtures;
    private final CourseCatalog catalog;

    public SugangController(SugangFixtures fixtures, CourseCatalog catalog) {
        this.fixtures = fixtures;
        this.catalog = catalog;
    }

    // =============================================================== NetFunnel 확인

    /**
     * 수강신청 화면 form_onload 의 첫 호출. 응답 {@code ds_netfunnel.check} 가 "Y" 면
     * 클라이언트가 전역변수 {@code gv_checkSugangNetfunnel} 을 "true" 로 세팅한다.
     *
     * <p>// CTF: 원본 동작 그대로 — {@code gfn_sugangNetfunnel} 이 이 전역변수를 읽자마자
     * {@code _g = "true"} 로 하드코딩 덮어쓰기 하므로 값이 무엇이든 흐름이 바뀌지 않는다.
     * 실제 분기는 {@code operEnv} 하나뿐이고, 이 복제본은 development 라 NetFunnel 대기열
     * (외부 도메인)을 아예 호출하지 않는다.
     */
    @PostMapping("/sugang/checkSugangNetfunnel.do")
    @ResponseBody
    public ResponseEntity<String> checkSugangNetfunnel(HttpServletRequest request) {
        if (!LoginController.isLoggedIn(request)) {
            return NexacroXmlWriter.toEntity(NexacroResponse.sessionExpired(null));
        }
        return NexacroXmlWriter.toEntity(NexacroResponse.ok()
                .add(new NexacroDataset("ds_netfunnel", SugangFixtures.NETFUNNEL_COLUMNS)
                        .addRow(SugangFixtures.netfunnel("N"))));
    }

    // =============================================================== 수강신청

    /**
     * 수강신청 초기 정보. outds 8종을 한 번에 내려준다.
     * {@code ds_result.code != 0} 이면 클라이언트가 msg 를 alert 하고 <b>탭을 닫는다</b>.
     */
    @PostMapping("/extCcrCTlsnReqForStud/getInitInfo.do")
    @ResponseBody
    public ResponseEntity<String> tlsnGetInitInfo(HttpServletRequest request) {
        String studId = LoginController.loginId(request);
        if (studId == null) {
            return NexacroXmlWriter.toEntity(NexacroResponse.sessionExpired(null));
        }
        Map<String, String> args = MainController.args(request);
        log.debug("수강신청 초기조회: studId={} netfunnelActionId={} netfunnelKey={}",
                studId, args.get("netfunnelActionId"), args.get("netfunnelKey"));

        // 장바구니를 미리 만들어 둔다(초기 시드 포함).
        cart(request);

        return NexacroXmlWriter.toEntity(NexacroResponse.ok()
                .add(resultDataset(CODE_OK, ""))
                .add(new NexacroDataset("ds_studInfo", SugangFixtures.STUD_INFO_COLUMNS)
                        .addRow(fixtures.studInfo(studId)))
                .add(new NexacroDataset("ds_studTlsnInfo", SugangFixtures.STUD_TLSN_INFO_COLUMNS)
                        .addRow(fixtures.studTlsnInfo(studId)))
                .add(new NexacroDataset("ds_tlsnStudInfo", SugangFixtures.TLSN_STUD_INFO_COLUMNS)
                        .addRow(fixtures.tlsnStudInfo(studId)))
                .add(new NexacroDataset("ds_yearSmtRcd", SugangFixtures.YEAR_SMT_RCD_COLUMNS)
                        .addRow(fixtures.yearSmtRcd(false)))
                .add(new NexacroDataset("ds_openDept", SugangFixtures.OPEN_DEPT_COLUMNS)
                        .addRows(fixtures.openDept()))
                .add(new NexacroDataset("ds_academic", SugangFixtures.ACADEMIC_COLUMNS)
                        .addRows(fixtures.academic()))
                // useMacro="Y" 면 클라이언트가 캡차 팝업(hak/ccr::extCcrCTlsnReqForStud_P01.xfdl)을
                // 여는데, 그 화면이 원본 수집분에 없어 신청 자체가 막힌다. 그래서 "N" 으로 둔다.
                .add(new NexacroDataset("ds_useMacro", SugangFixtures.USE_MACRO_COLUMNS)
                        .addRow(SugangFixtures.useMacro("N"))));
    }

    /**
     * 수강신청 내역 + 시간표 조회. 고유 파라미터가 없다 — 학년도/학기/학번을 서버가 판단한다.
     * {@code ds_tlsnTimeTable} 은 요일×교시 매트릭스이며 LTT 오름차순으로 내려간다.
     */
    @PostMapping("/extCcrCTlsnReqForStud/getTlsnReqList.do")
    @ResponseBody
    public ResponseEntity<String> tlsnGetReqList(HttpServletRequest request) {
        String studId = LoginController.loginId(request);
        if (studId == null) {
            return NexacroXmlWriter.toEntity(NexacroResponse.sessionExpired(null));
        }
        SugangCart cart = cart(request);
        List<Course> registered = courses(cart.regular);

        return NexacroXmlWriter.toEntity(NexacroResponse.ok()
                .add(new NexacroDataset("ds_tlsnTimeTable", SugangFixtures.TIME_TABLE_COLUMNS)
                        .addRows(fixtures.timeTable(registered)))
                .add(new NexacroDataset("ds_tlsnReqList", SugangFixtures.TLSN_REQ_LIST_COLUMNS)
                        .addRows(reqRows(cart.regular, studId,
                                SugangFixtures.TLSN_REQ_LIST_COLUMNS, "RE_TLSN_SB_CD_NM"))));
    }

    /**
     * 수강신청. args: schYearRcd, smtRcd, refKey, netfunnelActionId, netfunnelKey.
     *
     * <p>// CTF: 원본 동작 그대로 — 캡차 결과는 요청에 실리지 않는다(클라이언트 전용 검증).
     * NetFunnel 키도 검증하지 않는다.
     */
    @PostMapping("/extCcrCTlsnReqForStud/registCourse.do")
    @ResponseBody
    public ResponseEntity<String> tlsnRegistCourse(HttpServletRequest request) {
        String studId = LoginController.loginId(request);
        if (studId == null) {
            return NexacroXmlWriter.toEntity(NexacroResponse.sessionExpired(null));
        }
        Map<String, String> args = MainController.args(request);
        SugangCart cart = cart(request);

        Result r = register(cart.regular, args.get("refKey"), SugangFixtures.MAX_PNT);
        log.debug("수강신청: studId={} refKey={} → code={} msg={}",
                studId, args.get("refKey"), r.code, r.msg);
        return NexacroXmlWriter.toEntity(NexacroResponse.ok().add(resultDataset(r.code, r.msg)));
    }

    /**
     * 수강신청 취소. args: schYearRcd, smtRcd, refKey, tlsnRefKey, netfunnelActionId, netfunnelKey.
     *
     * <p>// CTF: 원본 동작 그대로 — SB_CD 가 {@code 900113506@@@@@@@@@} 인 과목의
     * "수강취소 불가" 판정은 클라이언트 {@code fn_deleteCourse} 안의 문자열 비교뿐이다.
     * 서버를 직접 호출하면 그대로 취소된다. 원본에 없던 검사를 새로 넣지 않는다.
     */
    @PostMapping("/extCcrCTlsnReqForStud/deleteCourse.do")
    @ResponseBody
    public ResponseEntity<String> tlsnDeleteCourse(HttpServletRequest request) {
        String studId = LoginController.loginId(request);
        if (studId == null) {
            return NexacroXmlWriter.toEntity(NexacroResponse.sessionExpired(null));
        }
        Map<String, String> args = MainController.args(request);
        SugangCart cart = cart(request);

        Result r = cancel(cart.regular, args.get("refKey"), args.get("tlsnRefKey"));
        log.debug("수강신청 취소: studId={} refKey={} tlsnRefKey={} → code={}",
                studId, args.get("refKey"), args.get("tlsnRefKey"), r.code);
        return NexacroXmlWriter.toEntity(NexacroResponse.ok().add(resultDataset(r.code, r.msg)));
    }

    // =============================================================== 예비수강신청

    /**
     * 예비수강신청 초기 정보. 수강신청과 outds 구성이 다르다 —
     * {@code ds_useMacro} 가 없고 {@code ds_list}(학점 이수 내역)가 추가된다.
     * NetFunnel 파라미터도 붙지 않는다.
     */
    @PostMapping("/extCcrCTlsnReqRsrvStud/getInitInfo.do")
    @ResponseBody
    public ResponseEntity<String> rsrvGetInitInfo(HttpServletRequest request) {
        String studId = LoginController.loginId(request);
        if (studId == null) {
            return NexacroXmlWriter.toEntity(NexacroResponse.sessionExpired(null));
        }
        cart(request);

        return NexacroXmlWriter.toEntity(NexacroResponse.ok()
                .add(resultDataset(CODE_OK, ""))
                .add(new NexacroDataset("ds_studInfo", SugangFixtures.STUD_INFO_COLUMNS)
                        .addRow(fixtures.studInfo(studId)))
                .add(new NexacroDataset("ds_studTlsnInfo", SugangFixtures.STUD_TLSN_INFO_COLUMNS)
                        .addRow(fixtures.studTlsnInfo(studId)))
                .add(new NexacroDataset("ds_tlsnStudInfo", SugangFixtures.TLSN_STUD_INFO_COLUMNS)
                        .addRow(fixtures.tlsnStudInfo(studId)))
                .add(new NexacroDataset("ds_yearSmtRcd", SugangFixtures.YEAR_SMT_RCD_COLUMNS)
                        .addRow(fixtures.yearSmtRcd(false)))
                .add(new NexacroDataset("ds_openDept", SugangFixtures.OPEN_DEPT_COLUMNS)
                        .addRows(fixtures.openDept()))
                .add(new NexacroDataset("ds_academic", SugangFixtures.ACADEMIC_COLUMNS)
                        .addRows(fixtures.academic()))
                .add(new NexacroDataset("ds_list", SugangFixtures.PNT_LIST_COLUMNS)
                        .addRows(fixtures.pntList(studId))));
    }

    /** 예비수강 신청내역. 시간표 데이터셋이 없고 재수강 컬럼 이름이 RE_NM 이다. */
    @PostMapping("/extCcrCTlsnReqRsrvStud/getTlsnReqList.do")
    @ResponseBody
    public ResponseEntity<String> rsrvGetReqList(HttpServletRequest request) {
        String studId = LoginController.loginId(request);
        if (studId == null) {
            return NexacroXmlWriter.toEntity(NexacroResponse.sessionExpired(null));
        }
        SugangCart cart = cart(request);
        return NexacroXmlWriter.toEntity(NexacroResponse.ok()
                .add(new NexacroDataset("ds_tlsnReqList", SugangFixtures.RSRV_TLSN_REQ_LIST_COLUMNS)
                        .addRows(reqRows(cart.reserve, studId,
                                SugangFixtures.RSRV_TLSN_REQ_LIST_COLUMNS, "RE_NM"))));
    }

    /**
     * 예비수강신청. args 는 {@code refKey} 하나뿐이다(학년도/학기도 안 온다).
     * 성공 시 클라이언트가 alert 없이 목록만 다시 조회한다.
     */
    @PostMapping("/extCcrCTlsnReqRsrvStud/registCourse.do")
    @ResponseBody
    public ResponseEntity<String> rsrvRegistCourse(HttpServletRequest request) {
        String studId = LoginController.loginId(request);
        if (studId == null) {
            return NexacroXmlWriter.toEntity(NexacroResponse.sessionExpired(null));
        }
        Map<String, String> args = MainController.args(request);
        SugangCart cart = cart(request);

        Result r = register(cart.reserve, args.get("refKey"), SugangFixtures.MAX_PNT);
        log.debug("예비수강신청: studId={} refKey={} → code={}", studId, args.get("refKey"), r.code);
        return NexacroXmlWriter.toEntity(NexacroResponse.ok().add(resultDataset(r.code, r.msg)));
    }

    /** 예비수강신청 취소. args: refKey, tlsnRefKey. */
    @PostMapping("/extCcrCTlsnReqRsrvStud/deleteCourse.do")
    @ResponseBody
    public ResponseEntity<String> rsrvDeleteCourse(HttpServletRequest request) {
        String studId = LoginController.loginId(request);
        if (studId == null) {
            return NexacroXmlWriter.toEntity(NexacroResponse.sessionExpired(null));
        }
        Map<String, String> args = MainController.args(request);
        SugangCart cart = cart(request);

        Result r = cancel(cart.reserve, args.get("refKey"), args.get("tlsnRefKey"));
        log.debug("예비수강 취소: studId={} refKey={} → code={}", studId, args.get("refKey"), r.code);
        return NexacroXmlWriter.toEntity(NexacroResponse.ok().add(resultDataset(r.code, r.msg)));
    }

    // =============================================================== 계절학기 수요조사

    /**
     * 계절학기 수요조사 초기 정보.
     * 여기서의 {@code ds_studInfo} 는 다른 화면과 이름만 같고 스키마가 다르다
     * (학적 상세 27컬럼 + YEAR_SMT_RCD_NM).
     */
    @PostMapping("/extCcrCTlsnReqForSmApp/getInitInfo.do")
    @ResponseBody
    public ResponseEntity<String> smGetInitInfo(HttpServletRequest request) {
        String studId = LoginController.loginId(request);
        if (studId == null) {
            return NexacroXmlWriter.toEntity(NexacroResponse.sessionExpired(null));
        }
        cart(request);
        return NexacroXmlWriter.toEntity(NexacroResponse.ok()
                .add(resultDataset(CODE_OK, ""))
                .add(new NexacroDataset("ds_studInfo", SugangFixtures.SM_STUD_INFO_COLUMNS)
                        .addRow(fixtures.smStudInfo(studId)))
                .add(new NexacroDataset("ds_yearSmtRcd", SugangFixtures.YEAR_SMT_RCD_COLUMNS)
                        .addRow(fixtures.yearSmtRcd(true))));
    }

    /** 계절학기 개설(수요조사) 목록. args: schYearRcd, smtRcd. */
    @PostMapping("/extCcrCTlsnReqForSmApp/getOpenList.do")
    @ResponseBody
    public ResponseEntity<String> smGetOpenList(HttpServletRequest request) {
        String studId = LoginController.loginId(request);
        if (studId == null) {
            return NexacroXmlWriter.toEntity(NexacroResponse.sessionExpired(null));
        }
        Map<String, String> args = MainController.args(request);
        log.debug("계절학기 개설목록: studId={} schYearRcd={} smtRcd={}",
                studId, args.get("schYearRcd"), args.get("smtRcd"));

        List<Map<String, Object>> rows = new ArrayList<>();
        int seq = 0;
        for (SmCourse c : fixtures.smCourses()) {
            rows.add(fixtures.smOpenRow(c, ++seq));
        }
        return NexacroXmlWriter.toEntity(NexacroResponse.ok()
                .add(new NexacroDataset("ds_list", SugangFixtures.SM_OPEN_LIST_COLUMNS)
                        .addRows(rows)));
    }

    /** 계절학기 수요조사 신청내역. args: schYearRcd, smtRcd. */
    @PostMapping("/extCcrCTlsnReqForSmApp/getReqList.do")
    @ResponseBody
    public ResponseEntity<String> smGetReqList(HttpServletRequest request) {
        String studId = LoginController.loginId(request);
        if (studId == null) {
            return NexacroXmlWriter.toEntity(NexacroResponse.sessionExpired(null));
        }
        SugangCart cart = cart(request);

        List<Map<String, Object>> rows = new ArrayList<>();
        int seq = 0;
        for (String key : cart.seasonal) {
            SmCourse c = fixtures.findSmCourseByKey(key);
            if (c != null) {
                rows.add(fixtures.smReqRow(c, ++seq));
            }
        }
        return NexacroXmlWriter.toEntity(NexacroResponse.ok()
                .add(new NexacroDataset("ds_reqList", SugangFixtures.SM_REQ_LIST_COLUMNS)
                        .addRows(rows)));
    }

    /**
     * 계절학기 수요조사 신청. 복합키 6개(saCd/saObjDivRcd/sbCd/sbObjDivRcd/cuCd/cuObjDivRcd)로
     * 과목을 식별한다 — 이 화면에는 refKey 개념이 없다.
     *
     * <p>클라이언트도 3과목 제한을 선검증하지만 서버가 다시 검증한다.
     */
    @PostMapping("/extCcrCTlsnReqForSmApp/registCourse.do")
    @ResponseBody
    public ResponseEntity<String> smRegistCourse(HttpServletRequest request) {
        String studId = LoginController.loginId(request);
        if (studId == null) {
            return NexacroXmlWriter.toEntity(NexacroResponse.sessionExpired(null));
        }
        Map<String, String> args = MainController.args(request);
        SugangCart cart = cart(request);

        SmCourse c = fixtures.findSmCourse(args.get("saCd"), args.get("saObjDivRcd"),
                args.get("sbCd"), args.get("sbObjDivRcd"),
                args.get("cuCd"), args.get("cuObjDivRcd"));
        Result r;
        if (c == null) {
            r = new Result(CODE_NOT_FOUND, "개설과목 정보를 찾을 수 없습니다.");
        } else if (cart.seasonal.contains(c.key())) {
            r = new Result(CODE_DUPLICATE, "[" + c.getSbNm() + "] 과목은 이미 신청하였습니다.");
        } else if (cart.seasonal.size() >= SugangFixtures.SM_MAX_COURSE) {
            r = new Result(CODE_LIMIT, SugangFixtures.SM_MAX_COURSE + "과목 이상 신청할 수 없습니다.");
        } else {
            cart.seasonal.add(c.key());
            r = new Result(CODE_OK, "");
        }
        log.debug("계절학기 수요조사 신청: studId={} sbCd={} → code={}",
                studId, args.get("sbCd"), r.code);
        return NexacroXmlWriter.toEntity(NexacroResponse.ok().add(resultDataset(r.code, r.msg)));
    }

    /** 계절학기 수요조사 신청 취소. 복합키 6개. 클라이언트는 confirm 없이 바로 호출한다. */
    @PostMapping("/extCcrCTlsnReqForSmApp/deleteCourse.do")
    @ResponseBody
    public ResponseEntity<String> smDeleteCourse(HttpServletRequest request) {
        String studId = LoginController.loginId(request);
        if (studId == null) {
            return NexacroXmlWriter.toEntity(NexacroResponse.sessionExpired(null));
        }
        Map<String, String> args = MainController.args(request);
        SugangCart cart = cart(request);

        SmCourse c = fixtures.findSmCourse(args.get("saCd"), args.get("saObjDivRcd"),
                args.get("sbCd"), args.get("sbObjDivRcd"),
                args.get("cuCd"), args.get("cuObjDivRcd"));
        Result r;
        if (c == null || !cart.seasonal.remove(c.key())) {
            r = new Result(CODE_NOT_FOUND, "신청 내역이 존재하지 않습니다.");
        } else {
            r = new Result(CODE_OK, "");
        }
        log.debug("계절학기 수요조사 취소: studId={} sbCd={} → code={}",
                studId, args.get("sbCd"), r.code);
        return NexacroXmlWriter.toEntity(NexacroResponse.ok().add(resultDataset(r.code, r.msg)));
    }

    // =============================================================== 개설과목조회 2종

    /**
     * 정규학기 개설과목조회(수강학년조회) 초기 정보.
     *
     * <p>이 화면의 {@code ds_studInfo}(6컬럼)와 {@code ds_yearSmtRcd}(14컬럼)는
     * 수강신청 화면과 스키마가 다르다.
     *
     * <p>실제 개설과목 목록은 탭 서브폼({@code _T01~_T05})이 각자
     * {@code extCcrCTlsnReqStudList/getOpenList.do} 로 조회한다.
     */
    @PostMapping("/extCcrCTlsnReqStudList/getInitInfo.do")
    @ResponseBody
    public ResponseEntity<String> studListGetInitInfo(HttpServletRequest request) {
        return listInitInfo(request, false);
    }

    /**
     * 계절학기 개설과목조회 초기 정보.
     * 원본 화면 코드가 {@code extCcrCTlsnReqStudList} 와 100% 동일하고 sController 와
     * 탭 서브폼 경로만 다르다 → 같은 로직에 계절학기 값만 갈아끼운다.
     */
    @PostMapping("/extCcrCTlsnReqStudSmList/getInitInfo.do")
    @ResponseBody
    public ResponseEntity<String> studSmListGetInitInfo(HttpServletRequest request) {
        return listInitInfo(request, true);
    }

    private ResponseEntity<String> listInitInfo(HttpServletRequest request, boolean seasonal) {
        String studId = LoginController.loginId(request);
        if (studId == null) {
            return NexacroXmlWriter.toEntity(NexacroResponse.sessionExpired(null));
        }
        return NexacroXmlWriter.toEntity(NexacroResponse.ok()
                .add(resultDataset(CODE_OK, ""))
                .add(new NexacroDataset("ds_studInfo", SugangFixtures.LIST_STUD_INFO_COLUMNS)
                        .addRow(fixtures.listStudInfo(studId, seasonal)))
                .add(new NexacroDataset("ds_studTlsnInfo", SugangFixtures.STUD_TLSN_INFO_COLUMNS)
                        .addRow(fixtures.studTlsnInfo(studId)))
                .add(new NexacroDataset("ds_yearSmtRcd", SugangFixtures.LIST_YEAR_SMT_COLUMNS)
                        .addRow(fixtures.listYearSmtRcd(seasonal)))
                .add(new NexacroDataset("ds_openDept", SugangFixtures.OPEN_DEPT_COLUMNS)
                        .addRows(fixtures.openDept()))
                .add(new NexacroDataset("ds_academic", SugangFixtures.ACADEMIC_COLUMNS)
                        .addRows(fixtures.academic())));
    }

    // =============================================================== 탭 서브폼 개설과목 목록

    /**
     * 수강신청 화면 탭 T01~T06 의 개설과목 목록.
     *
     * <p>args 는 {@code searchDiv='001'} 처럼 값이 작은따옴표로 감싸여 온다.
     * {@link MainController#args(HttpServletRequest)} 가 decodePercent + stripQuote 를
     * 이미 태워 주므로 여기서는 키로 꺼내 쓰기만 하면 된다(다른 .do 엔드포인트와 동일).
     *
     * <p>T06(예비수강내역)은 {@code searchDiv='090'} 으로 오며 개설과목 표가 아니라
     * <b>그 세션의 예비수강 신청분</b>을 같은 63컬럼으로 돌려준다.
     */
    @PostMapping("/extCcrCTlsnReqForStud/getOpenList.do")
    @ResponseBody
    public ResponseEntity<String> tlsnGetOpenList(HttpServletRequest request) {
        return openList(request, false, true, CourseCatalog.OPEN_LIST_COLUMNS);
    }

    /** 예비수강신청 화면 탭 T01~T05 의 개설과목 목록. 정규학기 개설분을 그대로 본다. */
    @PostMapping("/extCcrCTlsnReqRsrvStud/getOpenList.do")
    @ResponseBody
    public ResponseEntity<String> rsrvGetOpenList(HttpServletRequest request) {
        return openList(request, false, false, CourseCatalog.OPEN_LIST_COLUMNS);
    }

    /**
     * 정규학기 개설과목조회 탭 T01~T05. 조회 전용 화면이지만 목록 스키마는 동일하다.
     *
     * <p>단, 이 화면의 원본 xfdl 은 {@code undefined} 로 선언된 17개 컬럼만
     * {@code string/32} 로 적는다 → {@link CourseCatalog#OPEN_LIST_COLUMNS_STRING32}.
     */
    @PostMapping("/extCcrCTlsnReqStudList/getOpenList.do")
    @ResponseBody
    public ResponseEntity<String> studListGetOpenList(HttpServletRequest request) {
        return openList(request, false, false, CourseCatalog.OPEN_LIST_COLUMNS_STRING32);
    }

    /** 계절학기 개설과목조회 탭 T01~T05. 학기 표기만 계절학기로 바뀐다. */
    @PostMapping("/extCcrCTlsnReqStudSmList/getOpenList.do")
    @ResponseBody
    public ResponseEntity<String> studSmListGetOpenList(HttpServletRequest request) {
        return openList(request, true, false, CourseCatalog.OPEN_LIST_COLUMNS_STRING32);
    }

    /**
     * 개설과목 목록 공통 처리. outds 가 {@code ds_list=ds_list} 뿐이라
     * <b>ds_list 하나만</b> 내려준다(ds_result 는 이 요청에 없다).
     *
     * @param seasonal    계절학기 표기를 쓸 것인가
     * @param allowRsrv   {@code searchDiv=090}(예비수강내역) 탭을 가진 화면인가
     * @param columns     이 화면의 원본 xfdl 이 선언한 ds_list 스키마.
     *                    id·순서는 모든 화면이 같고 17개 컬럼의 type/size 표기만 갈린다.
     */
    private ResponseEntity<String> openList(HttpServletRequest request, boolean seasonal,
                                            boolean allowRsrv,
                                            List<kr.ac.woosuk.nwas.nexacro.NexacroColumn> columns) {
        String studId = LoginController.loginId(request);
        if (studId == null) {
            return NexacroXmlWriter.toEntity(NexacroResponse.sessionExpired(null));
        }
        Map<String, String> args = MainController.args(request);
        String searchDiv = nvl(args.get("searchDiv"));
        String campusDivRcd = nvl(args.get("campusDivRcd"));
        String saCd = nvl(args.get("saCd"));
        String academicCd = nvl(args.get("academicCd"));

        List<Map<String, Object>> rows;
        if (allowRsrv && CourseCatalog.DIV_RESERVE.equals(searchDiv)) {
            rows = catalog.openRows(courses(cart(request).reserve), seasonal);
        } else {
            rows = catalog.openList(searchDiv, campusDivRcd, saCd, academicCd, seasonal);
        }
        log.debug("개설과목 목록: studId={} searchDiv={} campusDivRcd={} saCd={} academicCd={} → {}건",
                studId, searchDiv, campusDivRcd, saCd, academicCd, rows.size());

        return NexacroXmlWriter.toEntity(NexacroResponse.ok()
                .add(new NexacroDataset("ds_list", columns).addRows(rows)));
    }

    // =============================================================== 학적정보 공통 서브폼

    /**
     * 학적정보 조회({@code ui/hak/csr/extCsrStudInfo.xfdl}). 여러 화면이 공용으로 include 한다.
     *
     * <p>outds 가 {@code ds_stud=ds_studInfo} 라 <b>응답 Dataset id 는 ds_studInfo</b> 여야 한다
     * (클라이언트는 outds 문자열의 우변으로 매칭한다). 항상 1행이다.
     *
     * <p>// CTF: 원본 동작 그대로 — 화면 {@code fn_search} 는 로그인 사용자가 학생/대학원생일 때
     * 전역 {@code Iject.$.id} 로 studId 를 <b>덮어쓰지만</b> 그 값을 args 에 다시 담지는 않는다.
     * 즉 다른 학번을 args 로 밀어 넣는 것을 막는 것은 화면 코드가 아니다. 이 복제본은
     * 세션의 로그인 아이디만 보고 응답한다(원본에 없던 검사를 새로 넣지도, 빼지도 않는다).
     */
    @PostMapping("/ExtCsrShregAdd/extCsrStudInfoList.do")
    @ResponseBody
    public ResponseEntity<String> csrStudInfoList(HttpServletRequest request) {
        String studId = LoginController.loginId(request);
        if (studId == null) {
            return NexacroXmlWriter.toEntity(NexacroResponse.sessionExpired(null));
        }
        log.debug("학적정보 조회: studId={}", studId);
        return NexacroXmlWriter.toEntity(NexacroResponse.ok()
                .add(new NexacroDataset("ds_studInfo", SugangFixtures.CSR_STUD_INFO_COLUMNS)
                        .addRow(fixtures.csrStudInfo(studId))));
    }

    /**
     * 증명사진 등록 스텁. args: {@code studId}, {@code strPhoto}(업로드된 파일명).
     *
     * <p>실제 파일은 이미 {@code gfn_uploadWsFile} 이 파일 서버로 올린 뒤라 이 호출은
     * 파일명 저장만 한다. outds 가 없으므로 {@code ErrorCode=0} 만 있으면 되고,
     * 클라이언트는 {@code gfn_setStatus("save")} 로 넘어간다.
     *
     * <p>이 복제본에는 저장소가 없어 받은 값을 로그로만 남긴다.
     */
    @PostMapping("/ExtCsrShregAdd/uploadImage.do")
    @ResponseBody
    public ResponseEntity<String> csrUploadImage(HttpServletRequest request) {
        String studId = LoginController.loginId(request);
        if (studId == null) {
            return NexacroXmlWriter.toEntity(NexacroResponse.sessionExpired(null));
        }
        Map<String, String> args = MainController.args(request);
        log.debug("증명사진 등록(스텁): studId={} argStudId={} strPhoto={}",
                studId, args.get("studId"), args.get("strPhoto"));
        return NexacroXmlWriter.toEntity(NexacroResponse.ok());
    }

    // =============================================================== 신청/취소 공통 로직

    /**
     * 신청 처리. 검증 순서는 사용자가 이해하기 쉬운 순서(존재 → 폐강 → 중복 → 정원 → 시간표 → 학점)다.
     *
     * @param maxPnt 최대 신청학점. 초과하면 거부한다.
     */
    private Result register(Map<String, Enrollment> basket, String refKey, int maxPnt) {
        Course target = fixtures.findByRefKey(refKey);
        if (target == null) {
            return new Result(CODE_NOT_FOUND, "개설강좌 정보를 찾을 수 없습니다.");
        }
        if (target.isClosed()) {
            return new Result(CODE_CLOSED, "[" + target.getSbNm() + "] 과목은 폐강되어 신청할 수 없습니다.");
        }

        List<Course> registered = courses(basket);
        for (Course c : registered) {
            if (c.getRefKey().equals(target.getRefKey())) {
                return new Result(CODE_DUPLICATE,
                        "[" + target.getSbNm() + "] 과목은 이미 신청하였습니다.");
            }
            if (c.getSbCd().equals(target.getSbCd())) {
                return new Result(CODE_DUPLICATE,
                        "[" + target.getSbNm() + "] 과목은 다른 분반으로 이미 신청하였습니다.");
            }
        }

        if (target.isFull()) {
            return new Result(CODE_CAPACITY,
                    "[" + target.getSbNm() + "] 과목은 수강인원이 초과되었습니다. ("
                            + target.getEnrolled() + "/" + target.getCapacity() + ")");
        }

        for (Course c : registered) {
            if (c.conflictsWith(target)) {
                return new Result(CODE_CONFLICT,
                        "[" + c.getSbNm() + "] 과목과 강의시간이 중복됩니다. ("
                                + c.firstConflictLabel(target) + ")");
            }
        }

        int total = 0;
        for (Course c : registered) {
            total += c.getPnt();
        }
        if (total + target.getPnt() > maxPnt) {
            return new Result(CODE_OVER_PNT,
                    "수강가능학점(" + maxPnt + "학점)을 초과하였습니다. 현재 " + total + "학점 신청 중입니다.");
        }

        basket.put(nextTlsnRefKey(basket), new Enrollment(target.getRefKey(), now(), ""));
        return new Result(CODE_OK, "");
    }

    /** 취소 처리. tlsnRefKey 로 찾고 refKey 가 함께 맞아야 지운다. */
    private Result cancel(Map<String, Enrollment> basket, String refKey, String tlsnRefKey) {
        if (tlsnRefKey == null || tlsnRefKey.isEmpty()) {
            return new Result(CODE_NOT_FOUND, "신청 내역이 존재하지 않습니다.");
        }
        Enrollment e = basket.get(tlsnRefKey);
        if (e == null || (refKey != null && !refKey.isEmpty() && !e.refKey.equals(refKey))) {
            return new Result(CODE_NOT_FOUND, "신청 내역이 존재하지 않습니다.");
        }
        basket.remove(tlsnRefKey);
        return new Result(CODE_OK, "");
    }

    /** 장바구니를 ds_tlsnReqList 행 목록으로 편다. */
    private List<Map<String, Object>> reqRows(Map<String, Enrollment> basket, String studId,
                                              List<kr.ac.woosuk.nwas.nexacro.NexacroColumn> columns,
                                              String reColumnId) {
        List<Map<String, Object>> rows = new ArrayList<>(basket.size());
        int seq = 0;
        for (Map.Entry<String, Enrollment> en : basket.entrySet()) {
            Course c = fixtures.findByRefKey(en.getValue().refKey);
            if (c == null) {
                continue;
            }
            rows.add(fixtures.tlsnReqRow(columns, reColumnId, c, studId, ++seq,
                    en.getKey(), en.getValue().applyDthr, en.getValue().reTlsnNm,
                    c.getEnrolled() + 1));
        }
        return rows;
    }

    /** 장바구니에 담긴 refKey 를 개설강좌 객체로 변환(순서 유지). */
    private List<Course> courses(Map<String, Enrollment> basket) {
        List<Course> out = new ArrayList<>(basket.size());
        for (Enrollment e : basket.values()) {
            Course c = fixtures.findByRefKey(e.refKey);
            if (c != null) {
                out.add(c);
            }
        }
        return out;
    }

    private NexacroDataset resultDataset(int code, String msg) {
        return new NexacroDataset("ds_result", SugangFixtures.RESULT_COLUMNS)
                .addRow(SugangFixtures.result(code, msg));
    }

    private static String now() {
        return new SimpleDateFormat("yyyyMMddHHmmss").format(new Date());
    }

    /** args 는 값이 비면 키 자체가 빠지기도 하고 빈 문자열로 오기도 한다. 둘 다 "" 로 맞춘다. */
    private static String nvl(String v) {
        return (v == null) ? "" : v.trim();
    }

    private static String nextTlsnRefKey(Map<String, Enrollment> basket) {
        // 세션 안에서만 유일하면 된다. 충돌 시 뒤로 밀어 확실히 새 키를 만든다.
        long n = basket.size() + 1;
        String key;
        do {
            key = String.format("TLSN%s%06d", kr.ac.woosuk.nwas.data.FixtureRepository.CUR_YEAR, n);
            n++;
        } while (basket.containsKey(key));
        return key;
    }

    // =============================================================== 세션 장바구니

    /** 세션 장바구니. 없으면 만들고 초기 신청내역을 시드한다. */
    private SugangCart cart(HttpServletRequest request) {
        HttpSession session = request.getSession(true);
        Object v = session.getAttribute(SESSION_CART);
        if (v instanceof SugangCart) {
            return (SugangCart) v;
        }
        SugangCart cart = new SugangCart();
        seed(cart);
        session.setAttribute(SESSION_CART, cart);
        return cart;
    }

    /**
     * 초기 신청내역 시드. 화면을 처음 열었을 때 목록이 비어 있지 않게 한다.
     * 수강취소 불가 과목(채플)과 재수강 과목이 하나씩 들어간다.
     */
    private void seed(SugangCart cart) {
        Map<String, String> reNames = fixtures.seedReTlsn();
        for (Course c : fixtures.seedRegular()) {
            cart.regular.put(nextTlsnRefKey(cart.regular),
                    new Enrollment(c.getRefKey(), now(), reNames.getOrDefault(c.getRefKey(), "")));
        }
        for (Course c : fixtures.seedReserve()) {
            cart.reserve.put(nextTlsnRefKey(cart.reserve),
                    new Enrollment(c.getRefKey(), now(), ""));
        }
        if (!fixtures.smCourses().isEmpty()) {
            cart.seasonal.add(fixtures.smCourses().get(0).key());
        }
    }

    /**
     * 세션에 담기는 신청 장바구니.
     *
     * <p>키는 {@code TLSN_REF_KEY}(신청 레코드 키), 값은 {@link Enrollment}.
     * 개설강좌 자체는 담지 않고 refKey 만 담는다 — 픽스처는 불변 싱글턴이다.
     */
    static final class SugangCart implements Serializable {

        private static final long serialVersionUID = 1L;

        /** 수강신청(정규학기). tlsnRefKey → 신청. */
        final LinkedHashMap<String, Enrollment> regular = new LinkedHashMap<>();
        /** 예비수강신청. tlsnRefKey → 신청. */
        final LinkedHashMap<String, Enrollment> reserve = new LinkedHashMap<>();
        /** 계절학기 수요조사. 복합키 문자열 목록(순서 유지). */
        final List<String> seasonal = new ArrayList<>();
    }

    /** 신청 1건. */
    static final class Enrollment implements Serializable {

        private static final long serialVersionUID = 1L;

        final String refKey;
        final String applyDthr;
        final String reTlsnNm;

        Enrollment(String refKey, String applyDthr, String reTlsnNm) {
            this.refKey = refKey;
            this.applyDthr = applyDthr;
            this.reTlsnNm = reTlsnNm;
        }
    }

    /** 업무 처리 결과 = ds_result 1행의 재료. */
    private static final class Result {

        final int code;
        final String msg;

        Result(int code, String msg) {
            this.code = code;
            this.msg = msg;
        }
    }
}
