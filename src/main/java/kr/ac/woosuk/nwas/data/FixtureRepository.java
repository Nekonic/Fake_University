package kr.ac.woosuk.nwas.data;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Repository;

import kr.ac.woosuk.nwas.nexacro.NexacroColumn;

/**
 * 전역 데이터셋 및 포틀릿용 <b>합성(더미) 데이터</b> 저장소.
 *
 * <p>여기에 담긴 값은 전부 명백한 가짜다 — 실명·실제 학번·주민번호·연락처·주소는 하나도 없다.
 * 원본 사이트에서는 {@code gds_userInfo} / {@code gds_dept} 의 값을 수집하지 않았고(컬럼명만 기록),
 * 나머지 데이터셋도 규모만 흉내낸다(원본 gds_cmmnCode 16,313행 → 여기서는 대표 코드군 375행).
 *
 * <p>컬럼 이름과 순서는 {@code temp/datasets/_schema.json} 실측값을 그대로 따른다.
 * {@code gds_menu} / {@code gds_myMenu} 를 제외한 전역 데이터셋은 xadl 의 useclientlayout 이 false 라
 * <b>응답 ColumnInfo 가 클라이언트 컬럼을 통째로 교체</b>하므로, 여기 정의가 곧 화면이 보게 될 스키마다.
 */
@Repository
public class FixtureRepository {

    // ================================================================= 컬럼 정의

    private static NexacroColumn s(String id) {
        return new NexacroColumn(id, "STRING", 256);
    }

    private static NexacroColumn s(String id, int size) {
        return new NexacroColumn(id, "STRING", size);
    }

    private static List<NexacroColumn> strings(String... ids) {
        List<NexacroColumn> cols = new ArrayList<>(ids.length);
        for (String id : ids) {
            cols.add(s(id));
        }
        return Collections.unmodifiableList(cols);
    }

    private static List<NexacroColumn> withRowMeta(List<NexacroColumn> tail) {
        List<NexacroColumn> cols = new ArrayList<>(tail.size() + 2);
        cols.add(new NexacroColumn("rowCheck", "STRING", 32));
        cols.add(new NexacroColumn("rowListNum", "INT", 8));
        cols.addAll(tail);
        return Collections.unmodifiableList(cols);
    }

    /** gds_userInfo — 84컬럼 (_schema.json 순서 그대로). */
    public static final List<NexacroColumn> USER_INFO_COLUMNS = strings(
            "addiDeptNo", "addiFlag", "addiOriDeptNm", "addiOriDeptNo", "adres1", "adres2",
            "appntGroupSe", "appntGroupSeNm", "appntSe", "appntSeNm", "asgnDeptCd",
            "asgnDeptDivRcd", "asgnDeptDivRcdNm", "asgnDeptNm", "campusSe", "campusSeNm",
            "certdn", "clsfSe", "clsfSeNm", "connectDate", "connectIp", "cprSe", "cprSeNm",
            "ctsAt", "deptNm", "deptNo", "email", "empno", "frgnrAt", "gradeSe", "gradeSeNm",
            "id", "inout", "jbgpSe", "jbgpSeNm", "jblnSe", "jblnSeNm", "lanDivRcd", "langCd",
            "loginId", "loginTypeSe", "majorNo", "managerAt", "mandateAt", "mandateFlag",
            "mandateId", "mbtlnum", "multiSclipst", "nltySe", "nltySeNm", "objId", "objNo",
            "ofcpsSe", "ofcpsSeNm", "offmTelno", "oriLoginId", "oriUserId", "ownhomTelno",
            "partyId", "pid", "staffGrpRcd", "staffGrpRcdNm", "staffSubGrpRcd",
            "staffSubGrpRcdNm", "pwdUpdateDate", "sclpstSe", "sclpstSeNm", "sclpstSttusSe",
            "sclpstSttusSeNm", "sclpstUpdYn", "sessionId", "sexdstnSe", "sexdstnSeNm", "ssn",
            "univGdhlNo", "univGdhlNm", "userDivRcd", "userDivRcdNm", "userId", "userNm",
            "userNmC", "userNmE", "userNmK", "zip");

    /** gds_dept — 72컬럼 (_schema.json 순서 그대로). */
    public static final List<NexacroColumn> DEPT_COLUMNS = strings(
            "rowCheck", "rowListNum", "deptType", "deptTypeNm", "deptCd", "begDt", "endDt",
            "objDivRcd", "udeptCd", "uobjDivRcd", "refKey", "deptNm", "shortNm", "certDeptNm",
            "deptDivRcd", "prtOrd", "lanDivRcd", "repDeptCd", "campusDivRcd", "dmnCd",
            "dmnLanDivRcd", "webmailRcd", "ogCd", "ogNm", "ogObjDivRcd", "expDt", "dgrCd",
            "ass", "onschYlt", "termUnitRcd", "fmPtmDivRcd", "dayNightDivRcd", "entrCapa",
            "frmtCapa", "gudProf", "regFeeCatRcd", "saDnDivRcd", "saPostDivRcd", "stGradeRcd",
            "stAss", "frmtSaCd", "natRcd", "cdPrp1", "spDnDivRcd", "crsDivRcd", "saCd", "saNm",
            "saObjDivRcd", "spCd", "spNm", "spObjDivRcd", "cmpDivRcd", "dclRcd", "minPnt",
            "minSbjCnt", "deptNmKr", "deptNmUs", "deptNmJp", "deptNmCn", "shortNmKr",
            "shortNmUs", "shortNmJp", "shortNmCn", "certDeptNmKr", "certDeptNmUs",
            "certDeptNmJp", "certDeptNmCn", "prtOrdKr", "prtOrdUs", "prtOrdJp", "prtOrdCn",
            "deptNo");

    /** gds_cmmnCode — 43컬럼 (_schema.json 순서 그대로). */
    public static final List<NexacroColumn> CMMN_CODE_COLUMNS = strings(
            "cd", "cdCls", "cdDesc", "cdLen", "cdNm", "cdPrp1", "cdPrp10", "cdPrp11", "cdPrp12",
            "cdPrp2", "cdPrp3", "cdPrp4", "cdPrp5", "cdPrp6", "cdPrp7", "cdPrp8", "cdPrp9",
            "cdShortNm", "codeId", "codeType", "codenm", "efftEndDt", "efftStDt", "extraCode1",
            "extraCode10", "extraCode11", "extraCode12", "extraCode2", "extraCode3",
            "extraCode4", "extraCode5", "extraCode6", "extraCode7", "extraCode8", "extraCode9",
            "lanDivRcd", "ogCd", "prtOrd", "stdYn", "ucd", "ucode", "ulanDivRcd",
            "unitSystemRcd");

    /** gds_message — 4컬럼. gfn_alertMsg/gfn_confirmMsg 가 msgCd 로 조회한다. */
    public static final List<NexacroColumn> MESSAGE_COLUMNS = strings("knd", "kndNm", "msg", "msgCd");

    /** gds_popup — 4컬럼. gfn_popup(popupCd) 이 url 컬럼의 xfdl 경로를 연다. */
    public static final List<NexacroColumn> POPUP_COLUMNS = strings("jobTyp", "popupCd", "popupNm", "url");

    /** gds_multiLang — 18컬럼. 조회 키는 langCd = knd + "_" + progrmId + "_" + 공백제거원문. */
    public static final List<NexacroColumn> MULTI_LANG_COLUMNS = withRowMeta(strings(
            "knd", "progrmId", "langCd", "lang", "korean", "koreanAbrv", "english",
            "englishAbrv", "china", "chinaAbrv", "japan", "japanAbrv", "german", "germanAbrv",
            "france", "franceAbrv"));

    /** gds_year — 30컬럼. */
    public static final List<NexacroColumn> YEAR_COLUMNS = withRowMeta(strings(
            "cd", "cdNm", "sysCd", "sysYear", "yearRcd", "yearNm", "year", "yearShortNm",
            "yearPrp1", "yearPrp2", "yearPrp3", "smtRcd", "smtNm", "smtPrp1", "smtPrp2",
            "actRcd", "actRcdNm", "stDt", "endDt", "stTime", "endTime", "stDthr", "endDthr",
            "keyStDt", "keyEndDt", "keyBegDt", "keyBefDt", "isPeriod"));

    /** gds_openMenu — 4컬럼. 순수 클라이언트 상태라 서버가 채우지 않는다(스키마만 제공). */
    public static final List<NexacroColumn> OPEN_MENU_COLUMNS =
            strings("winId", "menuSeq", "topMenuSeq", "title");

    /** gds_myMenu — 2컬럼. useclientlayout=true 라 응답 ColumnInfo 는 무시된다. */
    public static final List<NexacroColumn> MY_MENU_COLUMNS = strings("menuSeq", "menuNm");

    /**
     * PortletFragment_M08(학교공지사항) ds_notice.
     * 원본 결함: 셀 클릭 핸들러가 ColumnInfo 에 없는 {@code linkUrl} 을 읽는다 → 여기서 추가로 내려준다.
     */
    public static final List<NexacroColumn> NOTICE_COLUMNS = withRowMeta(strings(
            "code", "seqId", "fid", "title", "inpDate", "content", "linkUrl"));

    /** PortletFragment_M06(수강시간표) ds_list. */
    public static final List<NexacroColumn> SUUP_COLUMNS = Collections.unmodifiableList(Arrays.asList(
            new NexacroColumn("rowCheck", "STRING", 32),
            new NexacroColumn("rowListNum", "INT", 8),
            s("sbNm"), s("divclsCd", 20), s("cmpDivNm", 40),
            new NexacroColumn("pnt", "DECIMAL", 5),
            s("lttm"), s("prof", 40)));

    /**
     * PortletFragment_M05(학사일정) ds_list.
     * 원본 결함: grd_list 셀이 ColumnInfo 에 없는 {@code period} / {@code title} 에 바인딩돼 있다
     * → 두 컬럼을 추가로 내려줘야 달력 하단 목록에 글자가 뜬다.
     */
    public static final List<NexacroColumn> SCHEDULE_COLUMNS = withRowMeta(strings(
            "seqId", "nyeonDo", "syear", "smon", "sday", "eyear", "emon", "eday", "sdesc",
            "gubun", "subject", "buseo", "link", "sdate", "edate", "createUser", "createDate",
            "modifyUser", "modifyDate", "period", "title"));

    // ================================================================= 합성 상수

    /** 테스트 계정 학번. application.yml 의 nwas.login.* 과 맞춘다. */
    public static final String DEMO_STUDENT_NO = "20240001";
    public static final String DEMO_USER_NAME = "홍길동";
    public static final String DEMO_DEPT_CD = "0401";
    public static final String DEMO_DEPT_NM = "컴퓨터소프트웨어공학과";
    public static final String DEMO_COLLEGE_CD = "04";
    public static final String DEMO_COLLEGE_NM = "IT공과대학";

    /** 현재 학년도/학기 (합성 데이터 기준 시점). */
    public static final String CUR_YEAR = "2026";
    public static final String CUR_SMT_RCD = "20";
    public static final String CUR_SMT_NM = "2학기";

    // ================================================================= 공통 헬퍼

    private static Map<String, Object> blank(List<NexacroColumn> cols) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (NexacroColumn c : cols) {
            row.put(c.getId(), "");
        }
        return row;
    }

    private static void put(Map<String, Object> row, String key, Object value) {
        if (!row.containsKey(key)) {
            throw new IllegalArgumentException("unknown column: " + key);
        }
        row.put(key, value);
    }

    // ================================================================= gds_userInfo

    /**
     * 로그인 사용자 1행. 전부 합성값이며 개인정보는 들어 있지 않다.
     *
     * @param loginId 로그인 아이디(학번). null/빈 값이면 데모 학번을 쓴다.
     */
    public Map<String, Object> userInfo(String loginId) {
        String id = (loginId == null || loginId.trim().isEmpty()) ? DEMO_STUDENT_NO : loginId.trim();

        Map<String, Object> r = blank(USER_INFO_COLUMNS);
        put(r, "addiDeptNo", "");
        put(r, "addiFlag", "N");
        put(r, "addiOriDeptNm", "");
        put(r, "addiOriDeptNo", "");
        put(r, "adres1", "전라북도 완주군 삼례읍 예시로 000");
        put(r, "adres2", "000동 000호 (더미 주소)");
        put(r, "appntGroupSe", "");
        put(r, "appntGroupSeNm", "");
        put(r, "appntSe", "");
        put(r, "appntSeNm", "");
        put(r, "asgnDeptCd", DEMO_DEPT_CD);
        put(r, "asgnDeptDivRcd", "CD00101");
        put(r, "asgnDeptDivRcdNm", "학과");
        put(r, "asgnDeptNm", DEMO_DEPT_NM);
        put(r, "campusSe", "01");
        put(r, "campusSeNm", "본교");
        put(r, "certdn", "CN=DUMMY,OU=EXAMPLE,O=EXAMPLE,C=KR");
        put(r, "clsfSe", "");
        put(r, "clsfSeNm", "");
        put(r, "connectDate", "20260825120000");
        put(r, "connectIp", "127.0.0.1");
        put(r, "cprSe", "");
        put(r, "cprSeNm", "");
        // TopFrame.fn_set 이 겸임/겸직 버튼 생성 여부를 판단하는 플래그들
        put(r, "ctsAt", "N");
        put(r, "deptNm", DEMO_DEPT_NM);
        put(r, "deptNo", DEMO_DEPT_CD);
        put(r, "email", "student@example.ac.kr");
        put(r, "empno", id);
        put(r, "frgnrAt", "N");
        put(r, "gradeSe", "3");
        put(r, "gradeSeNm", "3학년");
        put(r, "id", id);
        put(r, "inout", "I");
        put(r, "jbgpSe", "");
        put(r, "jbgpSeNm", "");
        put(r, "jblnSe", "");
        put(r, "jblnSeNm", "");
        put(r, "lanDivRcd", "ko");
        put(r, "langCd", "ko");
        put(r, "loginId", id);
        put(r, "loginTypeSe", "ID");
        put(r, "majorNo", DEMO_DEPT_CD);
        // CTF: 원본 동작 그대로 (검증 없음)
        // managerAt / userDivRcd 는 클라이언트 데이터셋에만 존재하며 서버가 다시 검증하지 않는다.
        // gfn_getMenuAuth 는 managerAt=='Y' 면 isAdmin 을 승격시키고,
        // MDIFrame 탭 우클릭 메뉴는 userDivRcd=='CC00502' 만 보고 열린다.
        put(r, "managerAt", "N");
        put(r, "mandateAt", "N");
        put(r, "mandateFlag", "N");
        put(r, "mandateId", "");
        put(r, "mbtlnum", "010-0000-0000");
        put(r, "multiSclipst", "N");
        put(r, "nltySe", "KR");
        put(r, "nltySeNm", "대한민국");
        put(r, "objId", id);
        put(r, "objNo", id);
        put(r, "ofcpsSe", "");
        put(r, "ofcpsSeNm", "");
        put(r, "offmTelno", "063-000-0000");
        put(r, "oriLoginId", id);
        put(r, "oriUserId", id);
        put(r, "ownhomTelno", "063-000-0000");
        put(r, "partyId", id);
        put(r, "pid", "P" + id);
        put(r, "staffGrpRcd", "");
        put(r, "staffGrpRcdNm", "");
        put(r, "staffSubGrpRcd", "");
        put(r, "staffSubGrpRcdNm", "");
        put(r, "pwdUpdateDate", "20260101");
        put(r, "sclpstSe", "CC00501");
        put(r, "sclpstSeNm", "학부생");
        put(r, "sclpstSttusSe", "10");
        put(r, "sclpstSttusSeNm", "재학");
        put(r, "sclpstUpdYn", "N");
        put(r, "sessionId", "");
        put(r, "sexdstnSe", "1");
        put(r, "sexdstnSeNm", "남");
        // 명백한 더미 — 실제 형식만 흉내낸 0 문자열
        put(r, "ssn", "000000-0000000");
        put(r, "univGdhlNo", "01");
        put(r, "univGdhlNm", "학부");
        put(r, "userDivRcd", "CC00501");
        put(r, "userDivRcdNm", "학생");
        put(r, "userId", id);
        put(r, "userNm", DEMO_USER_NAME);
        put(r, "userNmC", "洪吉童");
        put(r, "userNmE", "HONG GILDONG");
        put(r, "userNmK", DEMO_USER_NAME);
        put(r, "zip", "00000");
        return r;
    }

    // ================================================================= gds_dept

    /** 소속 학과 1행 (합성). */
    public Map<String, Object> deptInfo() {
        Map<String, Object> r = blank(DEPT_COLUMNS);
        put(r, "rowCheck", "0");
        put(r, "rowListNum", "1");
        put(r, "deptType", "SA");
        put(r, "deptTypeNm", "학과");
        put(r, "deptCd", DEMO_DEPT_CD);
        put(r, "begDt", "20000301000000000");
        put(r, "endDt", "99991231235959999");
        put(r, "objDivRcd", "CD00101");
        put(r, "udeptCd", DEMO_COLLEGE_CD);
        put(r, "uobjDivRcd", "CD00100");
        put(r, "refKey", DEMO_DEPT_CD);
        put(r, "deptNm", DEMO_DEPT_NM);
        put(r, "shortNm", "컴소공");
        put(r, "certDeptNm", DEMO_DEPT_NM);
        put(r, "deptDivRcd", "CD00101");
        put(r, "prtOrd", "10");
        put(r, "lanDivRcd", "ko");
        put(r, "repDeptCd", DEMO_DEPT_CD);
        put(r, "campusDivRcd", "01");
        put(r, "dmnCd", "example.ac.kr");
        put(r, "dmnLanDivRcd", "ko");
        put(r, "webmailRcd", "N");
        put(r, "ogCd", DEMO_COLLEGE_CD);
        put(r, "ogNm", DEMO_COLLEGE_NM);
        put(r, "ogObjDivRcd", "CD00100");
        put(r, "expDt", "99991231");
        put(r, "dgrCd", "01");
        put(r, "ass", "40");
        put(r, "onschYlt", "4");
        put(r, "termUnitRcd", "SM");
        put(r, "fmPtmDivRcd", "1");
        put(r, "dayNightDivRcd", "1");
        put(r, "entrCapa", "40");
        put(r, "frmtCapa", "160");
        put(r, "gudProf", "");
        put(r, "regFeeCatRcd", "C");
        put(r, "saDnDivRcd", "1");
        put(r, "saPostDivRcd", "1");
        put(r, "stGradeRcd", "1");
        put(r, "stAss", "40");
        put(r, "frmtSaCd", DEMO_DEPT_CD);
        put(r, "natRcd", "KR");
        put(r, "cdPrp1", "");
        put(r, "spDnDivRcd", "1");
        put(r, "crsDivRcd", "01");
        put(r, "saCd", DEMO_DEPT_CD);
        put(r, "saNm", DEMO_DEPT_NM);
        put(r, "saObjDivRcd", "CD00101");
        put(r, "spCd", DEMO_DEPT_CD + "01");
        put(r, "spNm", "소프트웨어전공");
        put(r, "spObjDivRcd", "CD00102");
        put(r, "cmpDivRcd", "01");
        put(r, "dclRcd", "01");
        put(r, "minPnt", "130");
        put(r, "minSbjCnt", "40");
        put(r, "deptNmKr", DEMO_DEPT_NM);
        put(r, "deptNmUs", "Dept. of Computer Software Engineering");
        put(r, "deptNmJp", "コンピュータソフトウェア工学科");
        put(r, "deptNmCn", "计算机软件工程系");
        put(r, "shortNmKr", "컴소공");
        put(r, "shortNmUs", "CSE");
        put(r, "shortNmJp", "コンピュータ");
        put(r, "shortNmCn", "计软");
        put(r, "certDeptNmKr", DEMO_DEPT_NM);
        put(r, "certDeptNmUs", "Dept. of Computer Software Engineering");
        put(r, "certDeptNmJp", "コンピュータソフトウェア工学科");
        put(r, "certDeptNmCn", "计算机软件工程系");
        put(r, "prtOrdKr", "10");
        put(r, "prtOrdUs", "10");
        put(r, "prtOrdJp", "10");
        put(r, "prtOrdCn", "10");
        put(r, "deptNo", DEMO_DEPT_CD);
        return r;
    }

    // ================================================================= gds_cmmnCode

    /**
     * 코드군 정의. 형식: {@code codeId|codeId명|코드=명,코드=명,...}
     *
     * <p>comForm.__gfn_commonCodeToObjectMapping 은 기본적으로
     * {@code codeType=='CMN_CODE' && codeId=='<군>'} 으로 필터하고
     * codecolumn={@code ucode} / datacolumn={@code codenm} 을 읽는다.
     */
    private static final String[] CODE_GROUPS = {
            "CC005|사용자구분|CC00501=학생,CC00502=교직원,CC00509=외부인,CC00511=교수,CC00521=조교",
            "GRADE|학년|1=1학년,2=2학년,3=3학년,4=4학년,5=5학년",
            "SMT|학기|10=1학기,20=2학기,11=여름계절,21=겨울계절",
            "SEX|성별|1=남,2=여",
            "STAT|학적상태|10=재학,20=휴학,30=졸업,40=제적,50=자퇴,60=수료,70=졸업유예,80=재입학",
            "CMPDIV|이수구분|01=교양필수,02=교양선택,03=전공필수,04=전공선택,05=일반선택,06=교직,"
                    + "07=자유선택,08=복수전공",
            "SCAL|장학구분|S01=성적우수장학,S02=저소득층장학,S03=근로장학,S04=교외장학,"
                    + "S05=국가장학금I유형,S06=국가장학금II유형,S07=특기자장학,S08=교직원자녀장학,"
                    + "S09=면학장학,S10=신입생장학,S11=봉사장학,S12=외국인유학생장학",
            "PAY|납부구분|01=일시납,02=분할납부,03=신용카드,04=계좌이체,05=가상계좌,06=학자금대출",
            "GRD|성적등급|A+=A+,A0=A0,B+=B+,B0=B0,C+=C+,C0=C0,D+=D+,D0=D0,F=F,P=P,NP=NP,"
                    + "I=I(미완),W=W(철회),AU=AU(청강)",
            "CAMPUS|캠퍼스|01=본교,02=제2캠퍼스,03=연구캠퍼스",
            "COLG|단과대학|01=인문사회대학,02=경영행정대학,03=자연과학대학,04=IT공과대학,"
                    + "05=보건복지대학,06=의약학대학,07=예체능대학,08=교양대학,09=미래융합대학,"
                    + "10=일반대학원",
            "DEPT|학과|0101=국어국문학과,0102=영어영문학과,0103=중국어학과,0104=일본어학과,"
                    + "0201=경영학과,0202=회계학과,0203=행정학과,0204=경제학과,0301=수학과,"
                    + "0302=물리학과,0303=화학과,0304=생명과학과,0401=컴퓨터소프트웨어공학과,"
                    + "0402=정보통신공학과,0403=전기전자공학과,0404=인공지능학과,0405=건축공학과,"
                    + "0406=토목공학과,0501=간호학과,0502=사회복지학과,0503=물리치료학과,"
                    + "0504=작업치료학과,0601=약학과,0602=한약학과,0701=음악학과,0702=미술학과,"
                    + "0703=체육학과,0801=교양학부,0901=미래융합학부,1001=일반대학원공통",
            "BLDG|건물|B01=본관,B02=인문관,B03=경영관,B04=자연관,B05=공학관,B06=정보관,"
                    + "B07=보건관,B08=약학관,B09=예술관,B10=체육관,B11=도서관,B12=학생회관",
            "WEEK|요일|1=월,2=화,3=수,4=목,5=금,6=토,7=일",
            "PERIOD|교시|1=1교시,2=2교시,3=3교시,4=4교시,5=5교시,6=6교시,7=7교시,8=8교시,"
                    + "9=9교시,10=10교시,11=11교시,12=12교시",
            "NAT|국적|KR=대한민국,US=미국,JP=일본,CN=중국,VN=베트남,MN=몽골,UZ=우즈베키스탄,"
                    + "RU=러시아,PH=필리핀,ID=인도네시아,TH=태국,IN=인도,DE=독일,FR=프랑스,GB=영국",
            "DEGREE|학위과정|01=학사,02=석사,03=박사,04=석박사통합",
            "ENTR|입학구분|01=신입학,02=편입학,03=재입학,04=전과,05=학사편입,06=외국인특별전형,"
                    + "07=정원외,08=조기입학",
            "MILT|병역|1=미필,2=필,3=면제,4=복무중,5=해당없음,6=기타",
            "LANG|언어|ko=한국어,en=English,jp=日本語,cn=中文,de=Deutsch",
            "CERTI|증명서종류|C01=재학증명서,C02=졸업증명서,C03=성적증명서,C04=수료증명서,"
                    + "C05=휴학증명서,C06=제적증명서,C07=학위취득증명서,C08=교육비납입증명서,"
                    + "C09=등록금영수증,C10=장학금수혜증명서,C11=졸업예정증명서,C12=재적증명서,"
                    + "C13=출석부,C14=병역용재학증명서",
            "APLY|신청상태|01=신청,02=접수,03=승인,04=반려,05=취소,06=완료",
            "BBS|게시판|B01=학교공지사항,B02=학사공지,B03=장학공지,B04=취업공지,B05=일반공지,"
                    + "B06=자료실,B07=Q&A,B08=FAQ",
            "ROOM|강의실|R101=101호,R102=102호,R201=201호,R202=202호,R301=301호,R302=302호,"
                    + "R401=401호,R402=402호,L101=제1실습실,L102=제2실습실,L201=제3실습실,"
                    + "A101=대강당,A102=소강당,S101=세미나실1,S102=세미나실2",
            "BANK|은행|001=한국은행,002=산업은행,003=기업은행,004=국민은행,007=수협은행,"
                    + "011=농협은행,020=우리은행,023=SC제일은행,027=한국씨티은행,031=대구은행,"
                    + "032=부산은행,035=제주은행,037=전북은행,039=경남은행,081=하나은행,088=신한은행",
            "RECV|수령방법|01=본인수령,02=대리수령,03=우편발송,04=온라인발급",
            "RELA|가족관계|01=부,02=모,03=배우자,04=자녀,05=형제,06=자매,07=조부모,08=기타",
            "RELIG|종교|01=무교,02=기독교,03=천주교,04=불교,05=원불교,06=기타",
            "BLOOD|혈액형|A+=A형 Rh+,A-=A형 Rh-,B+=B형 Rh+,B-=B형 Rh-,O+=O형 Rh+,O-=O형 Rh-,"
                    + "AB+=AB형 Rh+,AB-=AB형 Rh-",
            "PRIZE|상벌구분|01=총장상,02=학장상,03=학과장상,04=경고,05=근신,06=유기정학",
            "LEAVE|휴학사유|01=일반휴학,02=군입대휴학,03=질병휴학,04=임신출산휴학,05=창업휴학,"
                    + "06=해외연수휴학,07=가사휴학,08=기타",
            "DROP|자퇴사유|01=진로변경,02=경제사정,03=건강사유,04=타대학진학,05=해외이주,06=기타",
            "REDU|감면구분|01=국가유공자,02=장애학생,03=기초생활수급,04=차상위계층,"
                    + "05=다자녀가정,06=교직원자녀",
            "DORM|기숙사|D01=제1생활관,D02=제2생활관,D03=제3생활관,D04=국제관,D05=대학원생활관,"
                    + "D11=2인실,D12=3인실,D13=4인실,D21=1학기입사,D22=2학기입사",
            "SPACE|체육시설|G01=대운동장,G02=체육관,G03=실내수영장,G04=테니스장,G05=농구장,"
                    + "G06=배드민턴장,G07=족구장,G08=헬스장,G09=탁구장,G10=다목적홀",
            "ABS|결석구분|01=공결,02=병결,03=경조사,04=예비군,05=지각,06=조퇴",
            "EVAL|강의평가항목|Q01=강의계획서 충실도,Q02=강의준비 성실도,Q03=강의내용 이해도,"
                    + "Q04=교재 및 자료 적절성,Q05=수업시간 준수,Q06=학습동기 유발,"
                    + "Q07=질의응답 충실도,Q08=평가 공정성,Q09=강의 만족도,Q10=재수강 의향",
            "YN|사용여부|Y=예,N=아니오",
            "MAJOR|전공구분|01=주전공,02=복수전공,03=부전공,04=연계전공,05=융합전공",
            "CRS|과정구분|01=정규과정,02=계절학기,03=학점교류,04=원격수업,05=현장실습",
            "SUBJ|교과구분|01=이론,02=실험,03=실습,04=이론실습,05=현장실습,06=온라인",
            "JOB|직업|01=학생,02=사무직,03=전문직,04=공무원,05=교육직,06=의료직,07=서비스직,"
                    + "08=생산직,09=자영업,10=농림어업,11=주부,12=무직",
            "AREA|지역|11=서울특별시,26=부산광역시,27=대구광역시,28=인천광역시,29=광주광역시,"
                    + "30=대전광역시,31=울산광역시,36=세종특별자치시,41=경기도,42=강원특별자치도,"
                    + "43=충청북도,44=충청남도,45=전북특별자치도,46=전라남도,47=경상북도,"
                    + "48=경상남도,50=제주특별자치도",
            "PHONE|통신사|01=SKT,02=KT,03=LGU+,04=알뜰폰,05=해외"
    };

    private static final List<Map<String, Object>> CMMN_CODES =
            Collections.unmodifiableList(buildCommonCodes());

    private static List<Map<String, Object>> buildCommonCodes() {
        List<Map<String, Object>> out = new ArrayList<>(400);
        for (String group : CODE_GROUPS) {
            String[] head = group.split("\\|", 3);
            String codeId = head[0];
            String codeIdNm = head[1];
            String[] entries = head[2].split(",");
            int ord = 0;
            for (String entry : entries) {
                int eq = entry.indexOf('=');
                String code = entry.substring(0, eq);
                String name = entry.substring(eq + 1);
                ord += 10;

                Map<String, Object> r = blank(CMMN_CODE_COLUMNS);
                put(r, "cd", code);
                put(r, "cdCls", codeId);
                put(r, "cdDesc", codeIdNm + " - " + name);
                put(r, "cdLen", String.valueOf(code.length()));
                put(r, "cdNm", name);
                put(r, "cdShortNm", name);
                put(r, "codeId", codeId);
                put(r, "codeType", "CMN_CODE");
                put(r, "codenm", name);
                put(r, "efftStDt", "19000101");
                put(r, "efftEndDt", "99991231");
                put(r, "lanDivRcd", "ko");
                put(r, "ogCd", "");
                put(r, "prtOrd", String.valueOf(ord));
                put(r, "stdYn", "Y");
                put(r, "ucd", code);
                put(r, "ucode", code);
                put(r, "ulanDivRcd", "ko");
                put(r, "unitSystemRcd", "CMN");
                out.add(r);
            }
        }
        return out;
    }

    /** 공통코드 마스터 (합성 375행 내외). */
    public List<Map<String, Object>> commonCodes() {
        return CMMN_CODES;
    }

    // ================================================================= gds_message

    /** {@code knd|msgCd|msg} — knd A=알림, C=확인, E=오류. */
    private static final String[] MESSAGES = {
            "C|탭전체닫기|열려 있는 모든 탭을 닫으시겠습니까?",
            "C|수정취소|수정 중인 내용이 있습니다. 저장하지 않고 닫으시겠습니까?",
            "C|저장|저장하시겠습니까?",
            "C|삭제|삭제하시겠습니까?",
            "C|신청|신청하시겠습니까?",
            "C|신청취소|신청을 취소하시겠습니까?",
            "C|승인|승인하시겠습니까?",
            "C|반려|반려하시겠습니까?",
            "C|제출|제출하시겠습니까?",
            "C|초기화|입력한 내용을 초기화하시겠습니까?",
            "C|로그아웃|로그아웃 하시겠습니까?",
            "C|종료|프로그램을 종료하시겠습니까?",
            "C|행삭제|선택한 행을 삭제하시겠습니까?",
            "C|전체삭제|전체 내역을 삭제하시겠습니까?",
            "C|엑셀다운로드|엑셀 파일로 내려받으시겠습니까?",
            "C|출력|출력하시겠습니까?",
            "C|재조회|변경된 내용이 사라집니다. 다시 조회하시겠습니까?",
            "C|즐겨찾기추가|즐겨찾기에 추가하시겠습니까?",
            "C|즐겨찾기삭제|즐겨찾기에서 삭제하시겠습니까?",
            "C|파일삭제|첨부파일을 삭제하시겠습니까?",
            "A|저장완료|저장되었습니다.",
            "A|삭제완료|삭제되었습니다.",
            "A|신청완료|신청되었습니다.",
            "A|신청취소완료|신청이 취소되었습니다.",
            "A|승인완료|승인 처리되었습니다.",
            "A|반려완료|반려 처리되었습니다.",
            "A|제출완료|제출되었습니다.",
            "A|처리완료|정상적으로 처리되었습니다.",
            "A|전송완료|전송되었습니다.",
            "A|업로드완료|파일이 업로드되었습니다.",
            "A|다운로드완료|파일 내려받기가 완료되었습니다.",
            "A|조회없음|조회된 자료가 없습니다.",
            "A|선택없음|선택된 자료가 없습니다.",
            "A|변경없음|변경된 내용이 없습니다.",
            "A|필수입력|필수 입력 항목입니다.",
            "A|조회조건|조회 조건을 입력해 주십시오.",
            "A|기간선택|조회 기간을 선택해 주십시오.",
            "A|학년도선택|학년도를 선택해 주십시오.",
            "A|학기선택|학기를 선택해 주십시오.",
            "A|학과선택|학과를 선택해 주십시오.",
            "A|과목선택|과목을 선택해 주십시오.",
            "A|파일선택|파일을 선택해 주십시오.",
            "A|행선택|처리할 행을 선택해 주십시오.",
            "A|중복확인|중복 확인을 해 주십시오.",
            "A|중복자료|이미 등록된 자료입니다.",
            "A|기간아님|신청 기간이 아닙니다.",
            "A|기간종료|신청 기간이 종료되었습니다.",
            "A|기간전|신청 기간이 아직 시작되지 않았습니다.",
            "A|권한없음|해당 기능에 대한 권한이 없습니다.",
            "A|로그아웃됨|로그아웃 되었습니다.",
            "A|세션만료|세션이 만료되었습니다. 다시 로그인해 주십시오.",
            "A|중복로그인|다른 곳에서 로그인하여 접속이 종료되었습니다.",
            "A|중복창|중복창이 감지되었습니다.",
            "A|최대탭|최대 열수 있는 메뉴 개수는 100개 입니다.",
            "A|화면없음|화면 정보를 찾을 수 없습니다.",
            "A|팝업없음|Popup not found!",
            "A|점검중|시스템 점검 중입니다. 잠시 후 이용해 주십시오.",
            "E|서버오류|오류가 발생하였습니다. 관리자에게 문의해 주십시오.",
            "E|통신오류|서버와 통신 중 오류가 발생하였습니다.",
            "E|DB오류|DB 데이터 처리중 오류가 발생하였습니다.",
            "E|요청없음|해당 요청을 찾을 수 없습니다.",
            "E|저장실패|저장에 실패하였습니다.",
            "E|삭제실패|삭제에 실패하였습니다.",
            "E|신청실패|신청 처리에 실패하였습니다.",
            "E|업로드실패|파일 업로드에 실패하였습니다.",
            "E|다운로드실패|파일 내려받기에 실패하였습니다.",
            "E|형식오류|입력 형식이 올바르지 않습니다.",
            "E|숫자만|숫자만 입력할 수 있습니다.",
            "E|날짜형식|날짜 형식이 올바르지 않습니다.",
            "E|이메일형식|이메일 주소 형식이 올바르지 않습니다.",
            "E|전화번호형식|전화번호 형식이 올바르지 않습니다.",
            "E|길이초과|입력 가능한 길이를 초과하였습니다.",
            "E|파일크기초과|첨부 가능한 파일 크기를 초과하였습니다.",
            "E|파일형식|허용되지 않는 파일 형식입니다.",
            "A|학점초과|신청 가능 학점을 초과하였습니다.",
            "A|학점미달|최소 신청 학점에 미달합니다.",
            "A|시간중복|이미 신청한 과목과 강의 시간이 중복됩니다.",
            "A|정원초과|해당 분반의 수강 정원이 초과되었습니다.",
            "A|재수강|재수강 대상 과목입니다. 계속 진행하시겠습니까?",
            "A|폐강|폐강된 과목입니다.",
            "A|선수과목|선수 과목을 이수하지 않았습니다.",
            "A|기수강|이미 이수한 과목입니다.",
            "A|수강신청완료|수강신청이 완료되었습니다.",
            "A|수강취소완료|수강신청이 취소되었습니다.",
            "A|성적미확정|성적이 아직 확정되지 않았습니다.",
            "A|성적이의완료|성적 이의신청이 접수되었습니다.",
            "A|등록미납|등록금 미납 상태입니다.",
            "A|등록완료|등록이 완료되었습니다.",
            "A|분할납부신청|분할납부를 신청하시겠습니까?",
            "A|증명서발급|증명서 발급을 신청하시겠습니까?",
            "A|증명서수수료|증명서 발급 수수료가 부과됩니다.",
            "A|우편발송|우편 발송은 영업일 기준 3일이 소요됩니다.",
            "A|장학신청완료|장학금 신청이 완료되었습니다.",
            "A|장학중복|이미 신청한 장학금이 있습니다.",
            "A|휴학신청완료|휴학 신청이 완료되었습니다.",
            "A|복학신청완료|복학 신청이 완료되었습니다.",
            "A|강의평가완료|강의평가가 완료되었습니다.",
            "A|강의평가미완료|강의평가를 완료해야 성적을 조회할 수 있습니다.",
            "A|설문완료|설문에 참여해 주셔서 감사합니다.",
            "A|개인정보동의|개인정보 수집 및 이용에 동의해 주십시오."
    };

    private static final List<Map<String, Object>> MESSAGE_ROWS =
            Collections.unmodifiableList(buildMessages());

    private static List<Map<String, Object>> buildMessages() {
        List<Map<String, Object>> out = new ArrayList<>(MESSAGES.length);
        for (String line : MESSAGES) {
            String[] f = line.split("\\|", 3);
            Map<String, Object> r = blank(MESSAGE_COLUMNS);
            put(r, "knd", f[0]);
            put(r, "kndNm", kndName(f[0]));
            put(r, "msgCd", f[1]);
            put(r, "msg", f[2]);
            out.add(r);
        }
        return out;
    }

    private static String kndName(String knd) {
        if ("C".equals(knd)) {
            return "확인";
        }
        if ("E".equals(knd)) {
            return "오류";
        }
        return "알림";
    }

    /** 메시지 카탈로그 (합성 100행). */
    public List<Map<String, Object>> messages() {
        return MESSAGE_ROWS;
    }

    // ================================================================= gds_popup

    /** {@code popupCd|popupNm|url} — gfn_popup(popupCd) 이 url 의 xfdl 을 모달로 연다. */
    private static final String[] POPUPS = {
            "CMM_PPUP_SMS_P00|SMS 발송|CMM/PPUP::CMM_PPUP_SMS_P00.xfdl",
            "CMM_PPUP_KAKAO_P00|알림톡 발송|CMM/PPUP::CMM_PPUP_KAKAO_P00.xfdl",
            "CMM_PPUP_EMAIL_P00|이메일 발송|CMM/PPUP::CMM_PPUP_EMAIL_P00.xfdl",
            "CMM_PPUP_MEMO_P00|쪽지 발송|CMM/PPUP::CMM_PPUP_MEMO_P00.xfdl",
            "CMM_PPUP_CHNG_P01|사용자 전환|CMM/PPUP::CMM_PPUP_CHNG_P01.xfdl",
            "CMM_PPUP_SWCH_P01|신분 전환|CMM/PPUP::CMM_PPUP_SWCH_P01.xfdl",
            "CMM_PPUP_SWCH_P02|겸임겸직 전환|CMM/PPUP::CMM_PPUP_SWCH_P02.xfdl",
            "CMM_PPUP_SYST_SCH_P01|학사일정 상세|CMM/PPUP::CMM_PPUP_SYST_SCH_P01.xfdl",
            "CMM_PPUP_MESSAGE|공통 메시지|CMM/PPUP::CMM_MESSAGE.xfdl",
            "CMM_PPUP_MESSAGE_BIG|공통 메시지(대)|CMM/PPUP::CMM_MESSAGE_BIG.xfdl",
            "CMM_PPUP_LOADING|로딩|CMM/PPUP::CMM_LOADING.xfdl",
            "CMM_PPUP_GRID_SORT|그리드 정렬|CMM/PPUP::CMM_GRID_SORT.xfdl",
            "CMM_PPUP_GRID_FILTER|그리드 필터|CMM/PPUP::CMM_GRID_FILTER.xfdl",
            "CMM_PPUP_GRID_COLUMN|그리드 컬럼설정|CMM/PPUP::CMM_GRID_COLUMN.xfdl",
            "CMM_PPUP_EXCEL_UPLOAD|엑셀 업로드|CMM/PPUP::CMM_EXCEL_UPLOAD.xfdl",
            "CMM_PPUP_FILE_P01|첨부파일|CMM/PPUP::CMM_PPUP_FILE_P01.xfdl",
            "CMM_PPUP_FILE_P02|첨부파일 미리보기|CMM/PPUP::CMM_PPUP_FILE_P02.xfdl",
            "CMM_PPUP_ZIP_P01|우편번호 검색|CMM/PPUP::CMM_PPUP_ZIP_P01.xfdl",
            "CMM_PPUP_CAL_P01|달력|CMM/PPUP::CMM_PPUP_CAL_P01.xfdl",
            "CMM_PPUP_PWD_P01|비밀번호 변경|CMM/PPUP::CMM_PPUP_PWD_P01.xfdl",
            "CMM_CODE_DEPT_P01|학과 검색|CMM/CODE::CMM_CODE_DEPT_P01.xfdl",
            "CMM_CODE_COLG_P01|단과대학 검색|CMM/CODE::CMM_CODE_COLG_P01.xfdl",
            "CMM_CODE_STUD_P01|학생 검색|CMM/CODE::CMM_CODE_STUD_P01.xfdl",
            "CMM_CODE_PROF_P01|교수 검색|CMM/CODE::CMM_CODE_PROF_P01.xfdl",
            "CMM_CODE_EMP_P01|교직원 검색|CMM/CODE::CMM_CODE_EMP_P01.xfdl",
            "CMM_CODE_SB_P01|교과목 검색|CMM/CODE::CMM_CODE_SB_P01.xfdl",
            "CMM_CODE_ROOM_P01|강의실 검색|CMM/CODE::CMM_CODE_ROOM_P01.xfdl",
            "CMM_CODE_BANK_P01|은행 검색|CMM/CODE::CMM_CODE_BANK_P01.xfdl",
            "CMM_CODE_CMMN_P01|공통코드 검색|CMM/CODE::CMM_CODE_CMMN_P01.xfdl",
            "CMM_CODE_YEAR_P01|학년도학기 검색|CMM/CODE::CMM_CODE_YEAR_P01.xfdl",
            "CMM_SYST_SCH_P01|학사일정 조회|CMM/SYST::CMM_SYST_SCH_P01.xfdl",
            "CMM_SYST_NOTI_P01|공지사항 상세|CMM/SYST::CMM_SYST_NOTI_P01.xfdl",
            "CMM_SYST_MENU_P01|메뉴 검색|CMM/SYST::CMM_SYST_MENU_P01.xfdl",
            "CMM_SYST_LOG_P01|접속로그 조회|CMM/SYST::CMM_SYST_LOG_P01.xfdl",
            "CMM_SYST_HELP_P01|도움말|CMM/SYST::CMM_SYST_HELP_P01.xfdl",
            "CCR_PPUP_P01|수강신청 상세|hak/ccr::extCcrCTlsnReqForStud_P01.xfdl",
            "CCR_PPUP_P02|강의계획서 조회|hak/ccr::extCcrCLectPlanView_P01.xfdl",
            "CCR_PPUP_P03|시간표 조회|hak/ccr::extCcrCScheduleView_P01.xfdl",
            "CSR_PPUP_P01|학생정보 상세|hak/csr::extCsrSStudInfo_P01.xfdl",
            "CSR_PPUP_P02|공결신청 상세|hak/csr::extCsrCAplyAbsent_P01.xfdl",
            "CSR_PPUP_P03|증명서 발급신청|hak/csr::extCsrCertiIssueReq_P01.xfdl",
            "CGD_PPUP_P01|성적 이의신청|hak/cgd::extCgdCRecAppeal_P01.xfdl",
            "CGD_PPUP_P02|성적 상세조회|hak/cgd::extCgdCRecDetail_P01.xfdl",
            "CSS_PPUP_P01|장학금 신청|hak/css::extCssCScalFeeAply_P01.xfdl",
            "CSS_PPUP_P02|장학금 상세|hak/css::extCssCScalFeeDetail_P01.xfdl",
            "CRS_PPUP_P01|등록금 고지서|hak/crs::extCrsCPaymentBill_P01.xfdl",
            "CRS_PPUP_P02|분할납부 신청|hak/crs::extCrsCDivPayAply_P01.xfdl",
            "CTE_PPUP_P01|교육이수 상세|hak/cte::extCteCEduDetail_P01.xfdl",
            "CCS_PPUP_P01|강의평가 문항|hak/ccs::extCcsCLectEvalItem_P01.xfdl",
            "ADR_PPUP_P01|생활관 신청|ppe/adr::extAdrCReqst_P01.xfdl",
            "ADR_PPUP_P02|생활관 납부|ppe/adr::extAdrPayment_P01.xfdl",
            "SSP_PPUP_P01|시설 예약|srv/ssp::extSspCSpaceUseApply_P01.xfdl",
            "VOT_PPUP_P01|투표 참여|srv/vot::extVotCVoteJoin_P01.xfdl",
            "PHY_PPUP_P01|건강검진 결과|ppe/phy::extPhyCHealthResult_P01.xfdl",
            "AKC_PPUP_P01|비교과 프로그램|ppe/akc::extAkcCProgramDetail_P01.xfdl"
    };

    private static final List<Map<String, Object>> POPUP_ROWS =
            Collections.unmodifiableList(buildPopups());

    private static List<Map<String, Object>> buildPopups() {
        List<Map<String, Object>> out = new ArrayList<>(POPUPS.length);
        for (String line : POPUPS) {
            String[] f = line.split("\\|", 3);
            Map<String, Object> r = blank(POPUP_COLUMNS);
            put(r, "jobTyp", f[0].startsWith("CMM_") ? "CMM" : "BIZ");
            put(r, "popupCd", f[0]);
            put(r, "popupNm", f[1]);
            put(r, "url", f[2]);
            out.add(r);
        }
        return out;
    }

    /** 팝업 레지스트리 (합성 56행). */
    public List<Map<String, Object>> popups() {
        return POPUP_ROWS;
    }

    // ================================================================= gds_multiLang

    /**
     * {@code 한국어|English} 쌍. 조회 키는 {@code W_CMM_LANG_<공백제거 한국어>} 로 만들어진다.
     *
     * <p>{@code lang} 컬럼은 한국어 원문을 그대로 넣는다 — gv_language 가 "ko" 인 기본 상태에서
     * 화면 문구가 바뀌지 않게 하기 위함이다.
     */
    private static final String[] MULTI_LANG = {
            "로그아웃|Logout", "로그인|Login", "메뉴|Menu", "메뉴닫기|Close Menu",
            "펼쳐보기|Expand All", "즐겨찾기|Favorites", "MY MENU|MY MENU", "홈|Home",
            "연장|Extend", "검색|Search", "조회|Search", "저장|Save", "삭제|Delete",
            "추가|Add", "수정|Modify", "취소|Cancel", "확인|OK", "닫기|Close",
            "초기화|Reset", "출력|Print", "엑셀|Excel", "엑셀다운로드|Excel Download",
            "업로드|Upload", "다운로드|Download", "첨부파일|Attachment", "미리보기|Preview",
            "신청|Apply", "신청취소|Cancel Application", "제출|Submit", "승인|Approve",
            "반려|Reject", "전체|All", "선택|Select", "전체선택|Select All",
            "탭전체닫기|Close All Tabs", "새창으로 열기|Open in New Window",
            "가로정렬|Tile Vertical", "계단식정렬|Cascade", "최대화|Maximize",
            "즐겨찾기추가|Add to Favorites", "학년도|Academic Year", "학기|Semester",
            "학번|Student No.", "성명|Name", "학과|Department", "단과대학|College",
            "학년|Grade", "학적|Status", "전공|Major", "이수구분|Course Type",
            "학점|Credits", "신청학점|Applied Credits", "취득학점|Earned Credits",
            "평점평균|GPA", "석차|Rank", "등급|Grade", "점수|Score", "과목|Subject",
            "과목코드|Subject Code", "분반|Division", "담당교수|Professor",
            "강의시간|Class Time", "강의실|Classroom", "시간표|Timetable",
            "수강신청|Course Registration", "성적조회|Grade Inquiry",
            "장학금|Scholarship", "등록금|Tuition", "납부|Payment", "환불|Refund",
            "증명서|Certificate", "발급|Issue", "휴학|Leave of Absence",
            "복학|Return to School", "졸업|Graduation", "학사일정|Academic Calendar",
            "공지사항|Notice", "바로가기|Shortcuts", "수강시간표|My Timetable",
            "학교공지사항|University Notices", "조회된 일정이 없습니다.|No schedule found.",
            "조회된 공지사항이 없습니다.|No notices found.", "조회된 자료가 없습니다.|No data found.",
            "필수 입력 항목입니다.|This field is required.", "저장되었습니다.|Saved successfully.",
            "삭제되었습니다.|Deleted successfully.", "신청되었습니다.|Application submitted.",
            "로그아웃 되었습니다.|You have been logged out.",
            "중복창이 감지되었습니다|Duplicate window detected.",
            "일|Sun", "월|Mon", "화|Tue", "수|Wed", "목|Thu", "금|Fri", "토|Sat",
            "년|Year", "월(月)|Month", "일(日)|Day", "기간|Period", "시작일|Start Date",
            "종료일|End Date", "등록일|Registered", "처리일자|Processed Date"
    };

    private static final List<Map<String, Object>> MULTI_LANG_ROWS =
            Collections.unmodifiableList(buildMultiLang());

    private static List<Map<String, Object>> buildMultiLang() {
        List<Map<String, Object>> out = new ArrayList<>(MULTI_LANG.length);
        int seq = 0;
        for (String line : MULTI_LANG) {
            String[] f = line.split("\\|", 2);
            String ko = f[0];
            String en = f[1];
            seq++;

            Map<String, Object> r = blank(MULTI_LANG_COLUMNS);
            put(r, "rowCheck", "0");
            put(r, "rowListNum", seq);
            put(r, "knd", "W");
            put(r, "progrmId", "CMM_LANG");
            // gfn_getCmmMultiLang: knd + "_" + progrmId + "_" + 원문에서 공백 제거
            put(r, "langCd", "W_CMM_LANG_" + ko.replace(" ", ""));
            put(r, "lang", ko);
            put(r, "korean", ko);
            put(r, "koreanAbrv", ko);
            put(r, "english", en);
            put(r, "englishAbrv", en);
            put(r, "china", ko);
            put(r, "chinaAbrv", ko);
            put(r, "japan", ko);
            put(r, "japanAbrv", ko);
            put(r, "german", en);
            put(r, "germanAbrv", en);
            put(r, "france", en);
            put(r, "franceAbrv", en);
            out.add(r);
        }
        return out;
    }

    /** 다국어 라벨 (합성 100행 내외). */
    public List<Map<String, Object>> multiLang() {
        return MULTI_LANG_ROWS;
    }

    // ================================================================= gds_year

    /** 학기 정의: {@code smtRcd|smtNm|시작MMdd|종료MMdd|연도오프셋(종료)} */
    private static final String[][] SEMESTERS = {
            {"10", "1학기", "0302", "0621", "0"},
            {"11", "여름계절학기", "0624", "0719", "0"},
            {"20", "2학기", "0901", "1221", "0"},
            {"21", "겨울계절학기", "1224", "0118", "1"}
    };

    private static final List<Map<String, Object>> YEAR_ROWS =
            Collections.unmodifiableList(buildYears());

    private static List<Map<String, Object>> buildYears() {
        List<Map<String, Object>> out = new ArrayList<>(28);
        int seq = 0;
        for (int year = 2020; year <= 2026; year++) {
            for (String[] smt : SEMESTERS) {
                seq++;
                String y = String.valueOf(year);
                String endYear = String.valueOf(year + Integer.parseInt(smt[4]));
                String stDt = y + smt[2];
                String endDt = endYear + smt[3];
                boolean current = CUR_YEAR.equals(y) && CUR_SMT_RCD.equals(smt[0]);

                Map<String, Object> r = blank(YEAR_COLUMNS);
                put(r, "rowCheck", "0");
                put(r, "rowListNum", seq);
                put(r, "cd", y + smt[0]);
                put(r, "cdNm", y + "학년도 " + smt[1]);
                put(r, "sysCd", "CB001");
                put(r, "sysYear", y);
                put(r, "yearRcd", y);
                put(r, "yearNm", y + "학년도");
                put(r, "year", y);
                put(r, "yearShortNm", y.substring(2));
                put(r, "yearPrp1", "");
                put(r, "yearPrp2", "");
                put(r, "yearPrp3", "");
                put(r, "smtRcd", smt[0]);
                put(r, "smtNm", smt[1]);
                put(r, "smtPrp1", "");
                put(r, "smtPrp2", "");
                put(r, "actRcd", "AC001");
                put(r, "actRcdNm", "학기");
                put(r, "stDt", stDt);
                put(r, "endDt", endDt);
                put(r, "stTime", "0900");
                put(r, "endTime", "1800");
                put(r, "stDthr", stDt + "090000000");
                put(r, "endDthr", endDt + "180000000");
                put(r, "keyStDt", stDt);
                put(r, "keyEndDt", endDt);
                put(r, "keyBegDt", stDt);
                put(r, "keyBefDt", stDt);
                put(r, "isPeriod", current ? "Y" : "N");
                out.add(r);
            }
        }
        return out;
    }

    /** 학년도/학기 (2020~2026 × 4학기 = 28행). */
    public List<Map<String, Object>> years() {
        return YEAR_ROWS;
    }

    // ================================================================= gds_myMenu

    /** 즐겨찾기 (합성). menuSeq 는 gds_menu.psv 에 실제로 존재하는 값이어야 한다. */
    private static final String[] MY_MENUS = {
            "6163|수강신청",
            "3062|공결신청",
            "3056|강의평가입력(학생용)"
    };

    private static final List<Map<String, Object>> MY_MENU_ROWS =
            Collections.unmodifiableList(buildMyMenus());

    private static List<Map<String, Object>> buildMyMenus() {
        List<Map<String, Object>> out = new ArrayList<>(MY_MENUS.length);
        for (String line : MY_MENUS) {
            String[] f = line.split("\\|", 2);
            Map<String, Object> r = blank(MY_MENU_COLUMNS);
            put(r, "menuSeq", f[0]);
            put(r, "menuNm", f[1]);
            out.add(r);
        }
        return out;
    }

    /** PortletFragment_M03(바로가기)이 그리는 즐겨찾기 목록. */
    public List<Map<String, Object>> myMenus() {
        return MY_MENU_ROWS;
    }

    // ================================================================= 학사공지

    /** {@code 제목|등록일|본문} */
    private static final String[] NOTICES = {
            "2026학년도 2학기 수강신청 안내|2026-08-03|2026학년도 2학기 수강신청은 8월 12일부터 8월 14일까지 진행됩니다. 학년별 신청 시간을 반드시 확인하시기 바랍니다.",
            "2026학년도 2학기 등록금 납부 안내|2026-08-10|등록금 납부 기간은 8월 17일부터 8월 21일까지입니다. 가상계좌는 학사정보시스템에서 확인할 수 있습니다.",
            "2026학년도 2학기 개강 안내|2026-08-24|2026학년도 2학기 개강일은 9월 1일입니다. 첫 주 수업은 정상 운영되니 시간표를 확인해 주십시오.",
            "2026학년도 2학기 국가장학금 2차 신청 안내|2026-08-05|한국장학재단 홈페이지에서 8월 18일까지 신청 가능합니다. 서류 제출 기한을 확인하시기 바랍니다.",
            "2026학년도 2학기 교내장학금 신청 안내|2026-08-18|교내장학금 신청은 학사정보시스템 장학 메뉴에서 9월 11일까지 접수합니다.",
            "2026학년도 2학기 휴학·복학 신청 안내|2026-08-06|휴학 및 복학 신청은 개강 후 4주 이내에 신청해야 하며, 지도교수 승인이 필요합니다.",
            "2026학년도 2학기 수강신청 변경(정정) 기간 안내|2026-08-27|수강 정정 기간은 9월 1일부터 9월 5일까지입니다. 정정 후 시간표를 반드시 확인하십시오.",
            "2026학년도 2학기 생활관 입사 안내|2026-08-12|생활관 입사일은 8월 30일이며, 입사 시 건강진단서를 지참해야 합니다.",
            "2026학년도 2학기 도서관 운영시간 변경 안내|2026-08-20|개강에 따라 9월 1일부터 도서관 운영시간이 09:00~22:00로 변경됩니다.",
            "2026학년도 2학기 성인지 교육 이수 안내|2026-09-07|전교생 필수 이수 과정입니다. 미이수 시 다음 학기 수강신청이 제한됩니다.",
            "2026학년도 2학기 강의평가 실시 안내|2026-11-30|강의평가 미참여 시 성적 조회가 제한됩니다. 12월 4일부터 12월 18일까지 참여해 주십시오.",
            "2026학년도 2학기 기말고사 시간표 공고|2026-12-01|기말고사는 12월 14일부터 12월 19일까지 실시합니다. 세부 시간표는 첨부파일을 확인하십시오.",
            "2026학년도 2학기 성적 입력 및 정정 기간 안내|2026-12-15|성적 확인 및 이의신청은 12월 28일부터 12월 30일까지 가능합니다.",
            "2026학년도 겨울계절학기 수강신청 안내|2026-11-16|겨울계절학기 수강신청은 12월 1일부터 12월 3일까지 진행됩니다.",
            "2027학년도 1학기 재입학 신청 안내|2026-12-07|재입학 신청은 1월 5일부터 1월 9일까지 학사지원팀으로 접수해 주십시오.",
            "2026학년도 후기 학위수여식 안내|2026-08-14|후기 학위수여식은 8월 21일 대강당에서 진행됩니다. 학위복 대여는 별도 안내합니다.",
            "교내 통합정보시스템 정기 점검 안내|2026-08-21|8월 23일 02:00~06:00 사이 시스템 점검이 진행되어 서비스 이용이 제한됩니다.",
            "학생 상담센터 심리검사 프로그램 참가자 모집|2026-09-14|재학생 대상 무료 심리검사 및 상담 프로그램 참가자를 모집합니다.",
            "2026학년도 2학기 비교과 프로그램 운영 안내|2026-09-02|취업역량 강화, 어학, 봉사 등 30여 개 비교과 프로그램이 운영됩니다.",
            "교내 학생증 재발급 및 모바일학생증 안내|2026-09-21|학생증 재발급은 학생지원팀에서 신청하며, 모바일학생증은 앱에서 발급 가능합니다."
    };

    private static final List<Map<String, Object>> NOTICE_ROWS =
            Collections.unmodifiableList(buildNotices());

    private static List<Map<String, Object>> buildNotices() {
        List<Map<String, Object>> out = new ArrayList<>(NOTICES.length);
        int seq = 0;
        for (String line : NOTICES) {
            String[] f = line.split("\\|", 3);
            seq++;
            String seqId = String.format("%06d", 100000 + seq);

            Map<String, Object> r = blank(NOTICE_COLUMNS);
            put(r, "rowCheck", "0");
            put(r, "rowListNum", seq);
            put(r, "code", "B01");
            put(r, "seqId", seqId);
            put(r, "fid", "");
            put(r, "title", f[0]);
            put(r, "inpDate", f[1]);
            put(r, "content", f[2]);
            // 원본 결함 보정: 셀 클릭 핸들러가 읽는 컬럼 (ColumnInfo 에 선언은 없었다)
            put(r, "linkUrl", "");
            out.add(r);
        }
        return out;
    }

    /** 학교공지사항 20건. */
    public List<Map<String, Object>> haksaNotices() {
        return NOTICE_ROWS;
    }

    // ================================================================= 수강시간표

    /** {@code 과목명|분반|이수구분|학점|강의시간|담당교수} */
    private static final String[] SUUP = {
            "자료구조|01|전공필수|3|월 3,4 / 수 3|김교수",
            "운영체제|02|전공필수|3|화 1,2 / 목 2|이교수",
            "데이터베이스|01|전공선택|3|월 5,6 / 금 5|박교수",
            "컴퓨터네트워크|01|전공선택|3|화 5,6 / 목 6|최교수",
            "소프트웨어공학|03|전공선택|3|수 1,2 / 금 1|정교수",
            "정보보호개론|01|교양선택|2|목 7,8|강교수"
    };

    private static final List<Map<String, Object>> SUUP_ROWS =
            Collections.unmodifiableList(buildSuup());

    private static List<Map<String, Object>> buildSuup() {
        List<Map<String, Object>> out = new ArrayList<>(SUUP.length);
        int seq = 0;
        for (String line : SUUP) {
            String[] f = line.split("\\|", 6);
            seq++;
            Map<String, Object> r = blank(SUUP_COLUMNS);
            put(r, "rowCheck", "0");
            put(r, "rowListNum", seq);
            put(r, "sbNm", f[0]);
            put(r, "divclsCd", f[1]);
            put(r, "cmpDivNm", f[2]);
            put(r, "pnt", f[3]);
            put(r, "lttm", f[4]);
            put(r, "prof", f[5]);
            out.add(r);
        }
        return out;
    }

    /** 수강시간표 6과목 (2026학년도 2학기 기준). */
    public List<Map<String, Object>> suupList() {
        return SUUP_ROWS;
    }

    // ================================================================= 학사일정

    /** {@code 시작일(yyyyMMdd)|종료일(yyyyMMdd)|구분|일정명|주관부서} */
    private static final String[] SCHEDULE = {
            "20260302|20260302|학사|2026학년도 1학기 개강|학사지원팀",
            "20260302|20260306|수업|1학기 수강신청 변경(정정) 기간|학사지원팀",
            "20260420|20260424|시험|1학기 중간고사|학사지원팀",
            "20260622|20260821|학사|하계 방학|학사지원팀",
            "20260624|20260719|수업|여름계절학기 운영|학사지원팀",
            "20260812|20260814|수업|2026학년도 2학기 수강신청|학사지원팀",
            "20260817|20260821|등록|2026학년도 2학기 등록금 납부|재무회계팀",
            "20260821|20260821|학사|2026학년도 후기 학위수여식|학사지원팀",
            "20260830|20260830|생활관|2학기 생활관 입사|생활관운영팀",
            "20260901|20260901|학사|2026학년도 2학기 개강|학사지원팀",
            "20260901|20260905|수업|2학기 수강신청 변경(정정) 기간|학사지원팀",
            "20260911|20260911|장학|2학기 교내장학금 신청 마감|학생지원팀",
            "20261019|20261023|시험|2학기 중간고사|학사지원팀",
            "20261204|20261218|수업|2학기 강의평가|교육혁신원",
            "20261214|20261219|시험|2학기 기말고사|학사지원팀"
    };

    private static final List<Map<String, Object>> SCHEDULE_ROWS =
            Collections.unmodifiableList(buildSchedule());

    private static List<Map<String, Object>> buildSchedule() {
        List<Map<String, Object>> out = new ArrayList<>(SCHEDULE.length);
        int seq = 0;
        for (String line : SCHEDULE) {
            String[] f = line.split("\\|", 5);
            String sdate = f[0];
            String edate = f[1];
            seq++;

            Map<String, Object> r = blank(SCHEDULE_COLUMNS);
            put(r, "rowCheck", "0");
            put(r, "rowListNum", seq);
            put(r, "seqId", String.format("%06d", 200000 + seq));
            put(r, "nyeonDo", CUR_YEAR);
            put(r, "syear", sdate.substring(0, 4));
            put(r, "smon", sdate.substring(4, 6));
            put(r, "sday", sdate.substring(6, 8));
            put(r, "eyear", edate.substring(0, 4));
            put(r, "emon", edate.substring(4, 6));
            put(r, "eday", edate.substring(6, 8));
            put(r, "sdesc", f[3]);
            put(r, "gubun", f[2]);
            put(r, "subject", f[3]);
            put(r, "buseo", f[4]);
            put(r, "link", "");
            put(r, "sdate", sdate);
            put(r, "edate", edate);
            put(r, "createUser", "SYSTEM");
            put(r, "createDate", "20260101");
            put(r, "modifyUser", "SYSTEM");
            put(r, "modifyDate", "20260101");
            // 원본 결함 보정: grd_list 가 바인딩하지만 ColumnInfo 에 없던 두 컬럼
            put(r, "period", dot(sdate) + (sdate.equals(edate) ? "" : " ~ " + dot(edate)));
            put(r, "title", f[3]);
            out.add(r);
        }
        return out;
    }

    private static String dot(String yyyymmdd) {
        return yyyymmdd.substring(0, 4) + "." + yyyymmdd.substring(4, 6) + "." + yyyymmdd.substring(6, 8);
    }

    /** 학사일정 15건 (2026학년도). */
    public List<Map<String, Object>> haksaSchedule() {
        return SCHEDULE_ROWS;
    }

    /**
     * 지정한 연/월에 걸쳐 있는 학사일정만 추린다.
     * PortletFragment_M05 는 ds_cond(yyyy,mm,dd)로 조회한다.
     */
    public List<Map<String, Object>> haksaSchedule(String yyyy, String mm) {
        if (yyyy == null || yyyy.trim().isEmpty() || mm == null || mm.trim().isEmpty()) {
            return SCHEDULE_ROWS;
        }
        String from = yyyy.trim() + pad2(mm.trim()) + "01";
        String to = yyyy.trim() + pad2(mm.trim()) + "31";
        List<Map<String, Object>> out = new ArrayList<>();
        int seq = 0;
        for (Map<String, Object> r : SCHEDULE_ROWS) {
            String sdate = String.valueOf(r.get("sdate"));
            String edate = String.valueOf(r.get("edate"));
            if (sdate.compareTo(to) <= 0 && edate.compareTo(from) >= 0) {
                Map<String, Object> copy = new LinkedHashMap<>(r);
                copy.put("rowListNum", ++seq);
                out.add(copy);
            }
        }
        return out;
    }

    private static String pad2(String s) {
        return s.length() == 1 ? "0" + s : s;
    }
}
