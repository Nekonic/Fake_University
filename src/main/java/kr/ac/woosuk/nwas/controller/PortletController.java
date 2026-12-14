package kr.ac.woosuk.nwas.controller;

import java.util.Map;

import javax.servlet.http.HttpServletRequest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseBody;

import kr.ac.woosuk.nwas.data.FixtureRepository;
import kr.ac.woosuk.nwas.nexacro.NexacroDataset;
import kr.ac.woosuk.nwas.nexacro.NexacroResponse;
import kr.ac.woosuk.nwas.nexacro.NexacroXmlReader;
import kr.ac.woosuk.nwas.nexacro.NexacroXmlWriter;

/**
 * 로그인 직후 첫 화면(MainPortlet_M10)의 4분할 포틀릿 중 서버를 호출하는 3개.
 *
 * <pre>
 *   div_portlet01  PortletFragment_M05  학사일정      → portlet/selectHaksaSchedule.do   (inds ds_cond)
 *   div_portlet02  PortletFragment_M03  바로가기      → 서버 호출 없음 (gds_myMenu 재배치)
 *   div_portlet04  PortletFragment_M08  학교공지사항  → portlet/selectHaksaNoticeList.do (inds [""])
 *   div_portlet03  PortletFragment_M06  수강시간표    → portlet/selectSuupList.do        (inds 없음)
 * </pre>
 *
 * <p>{@code sController} 가 {@code "portlet/"} 로 시작하면 ComService 가 음수 ErrorCode 를 받아도
 * 알림 팝업을 띄우지 않는다(조용히 실패). 그래서 여기 오류는 화면에 "조회된 …이 없습니다." 로만 보인다.
 */
@Controller
public class PortletController {

    private static final Logger log = LoggerFactory.getLogger(PortletController.class);

    private final FixtureRepository fixtures;

    public PortletController(FixtureRepository fixtures) {
        this.fixtures = fixtures;
    }

    // =================================================================== 학사일정

    /**
     * 학사일정. 유일하게 입력 데이터셋({@code ds_cond} = yyyy/mm/dd)을 쓰는 포틀릿이다.
     *
     * <p>{@code ds_cond} 가 없으면 원본 서버와 동일하게
     * {@code ErrorCode=-1}, {@code ErrorMsg="Required DataSet parameter 'ds_cond' is not present"}
     * 를 돌려준다(ANALYSIS 5절).
     */
    @PostMapping("/portlet/selectHaksaSchedule.do")
    @ResponseBody
    public ResponseEntity<String> selectHaksaSchedule(HttpServletRequest request) {
        Map<String, java.util.List<Map<String, String>>> in;
        try {
            in = NexacroXmlReader.read(MainController.readBody(request));
        } catch (IllegalArgumentException e) {
            // 깨진 XML 도 클라이언트가 프로토콜 오류에 쓰는 문구와 같은 -1 로 돌려준다.
            return NexacroXmlWriter.toEntity(
                    NexacroResponse.error(NexacroResponse.ERROR_PROTOCOL, e.getMessage()));
        }
        if (!in.containsKey("ds_cond")) {
            return NexacroXmlWriter.toEntity(NexacroResponse.missingDataset("ds_cond"));
        }

        Map<String, String> cond = NexacroXmlReader.firstRow(in, "ds_cond");
        String yyyy = cond.get("yyyy");
        String mm = cond.get("mm");

        if (!isLoggedIn(request)) {
            return NexacroXmlWriter.toEntity(NexacroResponse.sessionExpired(null));
        }

        return NexacroXmlWriter.toEntity(NexacroResponse.ok()
                .add(new NexacroDataset("ds_list", FixtureRepository.SCHEDULE_COLUMNS)
                        .addRows(fixtures.haksaSchedule(yyyy, mm))));
    }

    // =================================================================== 학교공지사항

    /**
     * 학교공지사항.
     *
     * <p>원본 화면은 {@code inds:[""]} 로 <b>빈 문자열 1개짜리 배열</b>을 넘겨 실제 전송되는
     * inDatasets 문자열도 비어 있다 — 즉 입력 데이터셋이 없다. 따라서 {@code ds_cond} 필수 검사를
     * 걸면 정상 요청까지 실패한다. 여기서는 원본대로 입력 데이터셋을 요구하지 않는다.
     *
     * <p>응답에는 ColumnInfo 에 선언되지 않았지만 셀 클릭 핸들러가 읽는 {@code linkUrl} 을 함께 싣는다
     * (원본 결함 보정 — 없으면 제목 클릭이 {@code undefined} 로 열린다).
     */
    @PostMapping("/portlet/selectHaksaNoticeList.do")
    @ResponseBody
    public ResponseEntity<String> selectHaksaNoticeList(HttpServletRequest request) {
        if (!isLoggedIn(request)) {
            return NexacroXmlWriter.toEntity(NexacroResponse.sessionExpired(null));
        }
        return NexacroXmlWriter.toEntity(NexacroResponse.ok()
                .add(new NexacroDataset("ds_notice", FixtureRepository.NOTICE_COLUMNS)
                        .addRows(fixtures.haksaNotices())));
    }

    // =================================================================== 수강시간표

    /**
     * 수강시간표. 조회 조건이 전혀 없다 — 학년도/학기/학번을 서버 세션에서만 판단한다.
     */
    @PostMapping("/portlet/selectSuupList.do")
    @ResponseBody
    public ResponseEntity<String> selectSuupList(HttpServletRequest request) {
        String loginId = LoginController.loginId(request);
        if (loginId == null) {
            return NexacroXmlWriter.toEntity(NexacroResponse.sessionExpired(null));
        }
        log.debug("수강시간표 조회: {} {}학년도 {}", loginId,
                FixtureRepository.CUR_YEAR, FixtureRepository.CUR_SMT_NM);
        return NexacroXmlWriter.toEntity(NexacroResponse.ok()
                .add(new NexacroDataset("ds_list", FixtureRepository.SUUP_COLUMNS)
                        .addRows(fixtures.suupList())));
    }

    private static boolean isLoggedIn(HttpServletRequest request) {
        return LoginController.isLoggedIn(request);
    }
}
