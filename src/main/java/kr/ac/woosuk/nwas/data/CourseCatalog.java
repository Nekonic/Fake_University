package kr.ac.woosuk.nwas.data;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Repository;

import kr.ac.woosuk.nwas.data.SugangFixtures.Course;
import kr.ac.woosuk.nwas.nexacro.NexacroColumn;

/**
 * 탭 서브폼 <b>개설과목 목록</b>({@code ds_list})의 스키마와 행 생성.
 *
 * <p>원본 수집분에서 확인된 탭 서브폼 22개가 전부 같은 요청을 보낸다:
 * <pre>
 *   { sController:"&lt;화면&gt;/getOpenList.do", svcid:"search",
 *     outds:["ds_list=ds_list"],
 *     args:["searchDiv='001'","campusDivRcd='...'","saCd='...'",
 *           "netfunnelActionId='search'","netfunnelKey='...'"] }
 * </pre>
 * 화면 4종 × 탭 5~6개:
 * <pre>
 *   extCcrCTlsnReqForStud    T01~T06  수강신청
 *   extCcrCTlsnReqRsrvStud   T01~T05  예비수강신청
 *   extCcrCTlsnReqStudList   T01~T05  정규학기 개설과목조회
 *   extCcrCTlsnReqStudSmList T01~T05  계절학기 개설과목조회
 * </pre>
 *
 * <p><b>ds_list 는 탭 전부 동일한 63컬럼</b>이다({@link #OPEN_LIST_COLUMNS}).
 * 컬럼 id / type / size / <b>순서</b>는
 * {@code temp/site/ui/hak/ccr/extCcrCTlsnReqForStud_T01.xfdl.js} 의
 * {@code new Dataset("ds_list",this)._setContents("<ColumnInfo>…")} 를 그대로 옮겼다.
 *
 * <p>수집분 실측: 21개 탭 서브폼의 id·순서는 <b>전부 동일</b>하고,
 * {@code extCcrCTlsnReqStudList_*} / {@code extCcrCTlsnReqStudSmList_*} 만
 * 아래 17개를 {@code type="undefined" size="0"} 대신 {@code type="string" size="32"} 로
 * 선언한다 — SP_CD_NM, EXP_RSN, EXP_YN, V_BUTTON, SP_CD, LEC_EVAL_SUM_YN, LECT_TIME_CNT,
 * RE_TLSN_YN_RCD, USE_LAN_RCD, LEC_EVAL_TYPE, LEC_EVAL_YN, DCL_RCD_NM, ORG_LEC_YN,
 * G_BUTTON, VIDEO_URL, DCL_RCD, TEAM_TEACH_YN.
 * 어차피 {@code undefined} 는 런타임에서 STRING 으로 강등되므로 화면이 보는 결과가 같다.
 * 그래서 데이터셋 정의는 하나만 둔다.
 *
 * <p>과목 데이터의 원천은 {@link SugangFixtures#courses()} <b>하나뿐</b>이다.
 * 목록에 실린 {@code REF_KEY} 를 그대로 {@code registCourse.do} 에 넘기면 신청된다 —
 * 두 곳에 표를 따로 두면 화면이 즉시 깨지므로 절대 복제하지 않는다.
 *
 * <p><b>원본 결함(재현만 한다)</b>
 * <ul>
 *   <li>// CTF: 원본 동작 그대로 — 그리드 "수강정원" 칸이 {@code bind:TLSN_REQ_COUNT} 인데
 *       ColumnInfo 에 그런 컬럼이 없다. 정원은 {@code TLSN_REQ_CAPA1} 에 들어 있다.
 *       응답 ColumnInfo 가 컬럼을 교체하므로 여기서 TLSN_REQ_COUNT 를 하나 더 실으면
 *       "고쳐"지지만, 원본에 없는 컬럼이라 63컬럼 그대로 둔다.</li>
 *   <li>{@code EXP_YN}/{@code EXP_RSN}(폐강 여부·사유)은 원본 선언이 {@code type="undefined"}
 *       라 화면이 아무 데도 쓰지 않는다. 폐강 과목도 목록에는 그냥 보이고,
 *       거부는 {@code registCourse.do} 서버 검증에서만 일어난다.</li>
 * </ul>
 */
@Repository
public class CourseCatalog {

    // ================================================================= searchDiv

    /** 전공 — {@code saCd}(개설학과)로 한 번 더 거른다. */
    public static final String DIV_MAJOR = "001";
    /** 교양필수. */
    public static final String DIV_GE_REQUIRED = "010";
    /** 교양선택 — {@code academicCd}(학년)로 한 번 더 거른다. */
    public static final String DIV_GE_ELECTIVE = "011";
    /** 교직. */
    public static final String DIV_TEACHING = "020";
    /** 자유선택. */
    public static final String DIV_FREE = "030";
    /**
     * 예비수강내역 — {@code extCcrCTlsnReqForStud_T06} 만 쓴다.
     * 개설과목 표가 아니라 <b>그 학생의 예비수강 신청분</b>을 같은 63컬럼으로 내려준다.
     */
    public static final String DIV_RESERVE = "090";

    // ================================================================= 컬럼 헬퍼

    private static NexacroColumn s(String id) {
        return new NexacroColumn(id, "string", 32);
    }

    private static NexacroColumn d(String id, int size) {
        return new NexacroColumn(id, "bigdecimal", size);
    }

    /**
     * 원본 선언이 {@code type="undefined" size="0"} 인 컬럼.
     *
     * <p>{@link NexacroColumn#declared} 를 쓰는 이유: 3-인자 생성자는 알 수 없는 타입을
     * 원본 런타임 {@code nexacro.DataUtils._addColumn} 과 똑같이 STRING/256 으로 강등하는데,
     * 그러면 응답 ColumnInfo 가 수집분과 바이트 단위로 어긋난다. 클라이언트는 받은 자리에서
     * 어차피 다시 강등하므로 화면 동작은 어느 쪽이든 같지만, 선언은 원본 그대로 내보낸다.
     */
    private static NexacroColumn u(String id) {
        return NexacroColumn.declared(id, "undefined", 0);
    }

    /**
     * ds_list — 탭 서브폼 22개 공통 63컬럼. <b>순서·타입·size 는 원본 그대로다.</b>
     *
     * <p>화면이 실제로 그리는 것은 SB_CD / SB_CD_NM / DIVCLS_CD / DIVCLS_NM / PNT /
     * PROF_NM / CLASSTIME_NM / CLASSROOM_NM / CMP_DIV_RCD_NM / SB_LVL_RCD_NM /
     * LECT_TYPE_RCD_NM / DAY_NIGHT_DIV_RCD_NM 이고, 신청은 REF_KEY + PNT 로 한다.
     */
    public static final List<NexacroColumn> OPEN_LIST_COLUMNS = Collections.unmodifiableList(
            Arrays.asList(
                    s("DIVCLS_CD"),
                    s("DAY_NIGHT_DIV_RCD_NM"),
                    s("SMT_RCD_NM"),
                    s("SA_POST_DIV_RCD"),
                    s("LAN_DIV_RCD"),
                    s("CLASSROOM_NM"),
                    s("SB_OBJ_DIV_RCD"),
                    s("CU_CD"),
                    s("DAY_NIGHT_DIV_RCD"),
                    d("PNT", 16),
                    s("SA_OBJ_DIV_RCD"),
                    u("SP_CD_NM"),
                    s("CU_CD_NM"),
                    s("DIVCLS_NM"),
                    s("SB_CD_NM"),
                    d("EPAC_TC", 16),
                    u("EXP_RSN"),
                    s("LECT_TYPE_RCD"),
                    u("EXP_YN"),
                    s("CLASSTIME_NM"),
                    u("V_BUTTON"),
                    s("EVAL_METHOD_RCD"),
                    u("SP_CD"),
                    s("SCH_YEAR_RCD_NM"),
                    s("CMP_DIV_RCD_NM"),
                    s("REC_SCALE_RCD"),
                    s("REC_SCALE_RCD_NM"),
                    s("PROF_NM"),
                    d("TLSN_REQ_CAPA1", 16),
                    s("SA_CD"),
                    s("CU_OBJ_DIV_RCD"),
                    s("rowCheck"),
                    s("SB_CAT_RCD"),
                    u("LEC_EVAL_SUM_YN"),
                    s("BUTTON"),
                    s("CMP_DIV_RCD"),
                    u("LECT_TIME_CNT"),
                    s("SA_CD_NM"),
                    s("SB_DIV_RCD"),
                    d("rowListNum", 8),
                    s("DIVCLS_SHORT_NM"),
                    s("SP_OBJ_DIV_RCD"),
                    u("RE_TLSN_YN_RCD"),
                    s("SB_CD"),
                    s("SB_LVL_RCD_NM"),
                    s("LECT_TYPE_RCD_NM"),
                    d("NUM", 16),
                    s("SCH_YEAR_RCD"),
                    u("USE_LAN_RCD"),
                    u("LEC_EVAL_TYPE"),
                    d("THEO_TC", 16),
                    s("EVAL_METHOD_SUB_RCD"),
                    u("LEC_EVAL_YN"),
                    u("DCL_RCD_NM"),
                    u("ORG_LEC_YN"),
                    u("G_BUTTON"),
                    u("VIDEO_URL"),
                    u("DCL_RCD"),
                    s("REF_KEY"),
                    s("SMT_RCD"),
                    u("TEAM_TEACH_YN"),
                    s("SB_TYPE_RCD"),
                    s("SB_LVL_RCD")));

    /**
     * ds_list — {@code extCcrCTlsnReqStudList_*} / {@code extCcrCTlsnReqStudSmList_*}(탭 10개) 판.
     *
     * <p>id 와 순서는 {@link #OPEN_LIST_COLUMNS} 와 완전히 같고, 위에서 {@code u()} 로 선언한
     * 17개만 {@code type="string" size="32"} 로 바뀐다. 수집분 21개 탭 서브폼을 전부 파싱해
     * 확인한 결과 차이는 이것뿐이라 표를 복제하지 않고 여기서 유도한다.
     *
     * <p>클라이언트 입장에서는 두 판이 동등하다({@code undefined} 는 어차피 STRING 으로
     * 강등된다). 그래도 화면별로 갈라 쓰는 이유는 응답 ColumnInfo 를 수집분과
     * 바이트 단위로 맞추기 위해서다.
     */
    public static final List<NexacroColumn> OPEN_LIST_COLUMNS_STRING32 =
            Collections.unmodifiableList(toString32(OPEN_LIST_COLUMNS));

    private static List<NexacroColumn> toString32(List<NexacroColumn> src) {
        List<NexacroColumn> out = new ArrayList<>(src.size());
        for (NexacroColumn c : src) {
            out.add("undefined".equals(c.getType()) ? s(c.getId()) : c);
        }
        return out;
    }

    // ================================================================= 코드 상수

    /** 주야간구분 — 이 복제본의 개설강좌는 전부 주간이다. */
    private static final String DAY_NIGHT_DIV_RCD = "CA02501";
    private static final String DAY_NIGHT_DIV_RCD_NM = "주간";

    /** 교과목구분 / 교과목유형 — 전부 정규 교과목이다. */
    private static final String SB_DIV_RCD = "CA00201";
    private static final String SB_TYPE_RCD = "CA00101";

    /** 강의유형: 이론 / 이론+실습. */
    private static final String LECT_TYPE_THEORY = "CA03301";
    private static final String LECT_TYPE_THEORY_NM = "이론";
    private static final String LECT_TYPE_MIXED = "CA03302";
    private static final String LECT_TYPE_MIXED_NM = "이론실습";

    /** 성적평가 척도: 상대평가 / P·F(0학점 과목). */
    private static final String REC_SCALE_REL = "CA07201";
    private static final String REC_SCALE_REL_NM = "상대평가";
    private static final String REC_SCALE_PF = "CA07202";
    private static final String REC_SCALE_PF_NM = "P/F";

    /** 평가방법 — 정기시험 고정. */
    private static final String EVAL_METHOD_RCD = "CA07301";

    /** 교과목수준(SB_LVL_RCD) — 개설학년으로 정한다. 인덱스 = 학년. */
    private static final String[] SB_LVL_RCD = {"", "CA06101", "CA06102", "CA06103", "CA06104"};
    private static final String[] SB_LVL_NM = {"", "기초", "핵심", "심화", "응용"};

    /** 교과목 분류(SB_CAT_RCD) — 이수구분에서 유도한다. */
    private static String sbCatRcd(String cmpDivRcd) {
        switch (cmpDivRcd) {
            case "CA00810":
            case "CA00811":
                return "CA05101";  // 전공
            case "CA00820":
            case "CA00821":
                return "CA05102";  // 교양
            case "CA00830":
                return "CA05103";  // 교직
            default:
                return "CA05104";  // 자유선택
        }
    }

    private final SugangFixtures fixtures;

    public CourseCatalog(SugangFixtures fixtures) {
        this.fixtures = fixtures;
    }

    // ================================================================= 조회

    /**
     * 개설과목 목록. 정규학기 기준이다.
     *
     * @param searchDiv     {@link #DIV_MAJOR} 등. 빈 값이면 아무것도 걸러지지 않아 전체가 나온다.
     * @param campusDivRcd  캠퍼스. 이 복제본은 {@link SugangFixtures#CAMPUS_DIV_RCD} 한 곳뿐이라
     *                      다른 캠퍼스를 고르면 빈 목록이 된다(원본도 개설이 없으면 0건이다).
     * @param saCd          개설학과. {@code searchDiv=001} 에서만 쓴다. 빈 값이면 전 학과.
     * @param academicCd    학년("1"~"4"). {@code searchDiv=011} 에서만 쓴다. 빈 값이면 전 학년.
     */
    public List<Map<String, Object>> openList(String searchDiv, String campusDivRcd,
                                              String saCd, String academicCd) {
        return openList(searchDiv, campusDivRcd, saCd, academicCd, false);
    }

    /** 위와 같고 {@code seasonal=true} 면 학기 표기만 계절학기로 바뀐다(개설과목조회 계절학기 화면). */
    public List<Map<String, Object>> openList(String searchDiv, String campusDivRcd,
                                              String saCd, String academicCd, boolean seasonal) {
        return openRows(filter(searchDiv, campusDivRcd, saCd, academicCd), seasonal);
    }

    /** searchDiv 로 개설강좌를 거른다. 원본 표 순서를 유지한다. */
    public List<Course> filter(String searchDiv, String campusDivRcd,
                               String saCd, String academicCd) {
        String div = nvl(searchDiv);
        String campus = nvl(campusDivRcd);
        String dept = nvl(saCd);
        String grade = nvl(academicCd);

        // 이 복제본의 개설강좌는 전부 한 캠퍼스 소속이다. 다른 캠퍼스면 개설 0건.
        if (!campus.isEmpty() && !SugangFixtures.CAMPUS_DIV_RCD.equals(campus)) {
            return Collections.emptyList();
        }

        List<Course> out = new ArrayList<>();
        for (Course c : fixtures.courses()) {
            if (!matches(div, c, dept, grade)) {
                continue;
            }
            out.add(c);
        }
        return out;
    }

    private static boolean matches(String div, Course c, String saCd, String academicCd) {
        String cmp = c.getCmpDivRcd();
        switch (div) {
            case DIV_MAJOR:
                if (!"CA00810".equals(cmp) && !"CA00811".equals(cmp)) {
                    return false;
                }
                return saCd.isEmpty() || saCd.equals(c.getSaCd());
            case DIV_GE_REQUIRED:
                return "CA00820".equals(cmp);
            case DIV_GE_ELECTIVE:
                if (!"CA00821".equals(cmp)) {
                    return false;
                }
                return academicCd.isEmpty() || academicCd.equals(String.valueOf(c.getGrade()));
            case DIV_TEACHING:
                return "CA00830".equals(cmp);
            case DIV_FREE:
                return "CA00840".equals(cmp);
            default:
                // 알 수 없는 searchDiv 는 원본도 조건이 안 붙어 전체가 나온다.
                return true;
        }
    }

    // ================================================================= 행 생성

    /** 개설강좌 목록을 ds_list 행으로 편다. rowListNum 은 1부터. */
    public List<Map<String, Object>> openRows(List<Course> courses, boolean seasonal) {
        if (courses == null || courses.isEmpty()) {
            return Collections.emptyList();
        }
        List<Map<String, Object>> out = new ArrayList<>(courses.size());
        int seq = 0;
        for (Course c : courses) {
            out.add(openRow(c, ++seq, seasonal));
        }
        return out;
    }

    /** ds_list 1행. 63컬럼을 전부 채운다(값이 없는 코드 컬럼은 빈 문자열로 남는다). */
    public Map<String, Object> openRow(Course c, int seq, boolean seasonal) {
        Map<String, Object> r = SugangFixtures.blank(OPEN_LIST_COLUMNS);

        // --- 그리드 공통 ---------------------------------------------------------
        SugangFixtures.put(r, "rowCheck", "0");
        SugangFixtures.put(r, "rowListNum", seq);
        // 그리드 1번 칸은 displaytype="buttoncontrol" 에 text="신청" 이 박혀 있어 이 값을
        // 읽지 않는다. 그래도 원본 표에 있는 컬럼이므로 같은 라벨을 실어 둔다.
        SugangFixtures.put(r, "BUTTON", "신청");

        // --- 신청에 실제로 쓰이는 두 값 ------------------------------------------
        // fn_registCourse 가 REF_KEY 와 PNT 만 읽어 부모 폼의 registCourse.do 로 넘긴다.
        SugangFixtures.put(r, "REF_KEY", c.getRefKey());
        SugangFixtures.put(r, "PNT", c.getPnt());

        // --- 교과목 ---------------------------------------------------------------
        SugangFixtures.put(r, "SB_CD", c.getSbCd());
        SugangFixtures.put(r, "SB_CD_NM", c.getSbNm());
        SugangFixtures.put(r, "SB_OBJ_DIV_RCD", SugangFixtures.SB_OBJ_DIV_RCD);
        SugangFixtures.put(r, "SB_DIV_RCD", SB_DIV_RCD);
        SugangFixtures.put(r, "SB_TYPE_RCD", SB_TYPE_RCD);
        SugangFixtures.put(r, "SB_CAT_RCD", sbCatRcd(c.getCmpDivRcd()));

        // --- 분반 -----------------------------------------------------------------
        SugangFixtures.put(r, "DIVCLS_CD", c.getDivclsCd());
        SugangFixtures.put(r, "DIVCLS_NM", c.getDivclsCd() + "분반");
        SugangFixtures.put(r, "DIVCLS_SHORT_NM", c.getDivclsCd());

        // --- 담당/시간/장소 --------------------------------------------------------
        SugangFixtures.put(r, "PROF_NM", c.getProfNm());
        SugangFixtures.put(r, "CLASSTIME_NM", c.getClasstimeNm());
        SugangFixtures.put(r, "CLASSROOM_NM", c.getClassroomNm());
        SugangFixtures.put(r, "LECT_TIME_CNT", String.valueOf(c.getSlots().size()));

        // --- 정원/신청인원 ---------------------------------------------------------
        // TLSN_REQ_CAPA1 = 수강정원, NUM = 현재 신청인원.
        // // CTF: 원본 동작 그대로 — 그리드가 bind:TLSN_REQ_COUNT 를 보는데 그런 컬럼이 없다.
        SugangFixtures.put(r, "TLSN_REQ_CAPA1", c.getCapacity());
        SugangFixtures.put(r, "NUM", c.getEnrolled());

        // --- 이수구분 / 학년 / 학과 -------------------------------------------------
        SugangFixtures.put(r, "CMP_DIV_RCD", c.getCmpDivRcd());
        SugangFixtures.put(r, "CMP_DIV_RCD_NM", c.getCmpDivRcdNm());
        // SCH_YEAR_RCD 는 이 데이터셋에서 '개설학년'이다. 값 공간이 ds_academic 콤보
        // (CD="1".."4")와 같아야 교양선택 탭의 academicCd 필터가 맞물린다.
        SugangFixtures.put(r, "SCH_YEAR_RCD", String.valueOf(c.getGrade()));
        SugangFixtures.put(r, "SCH_YEAR_RCD_NM", c.getGrade() + "학년");
        SugangFixtures.put(r, "SA_CD", c.getSaCd());
        SugangFixtures.put(r, "SA_CD_NM", c.getSaNm());
        SugangFixtures.put(r, "SA_OBJ_DIV_RCD", SugangFixtures.SA_OBJ_DIV_RCD);

        // --- 학기 -----------------------------------------------------------------
        SugangFixtures.put(r, "SMT_RCD",
                seasonal ? SugangFixtures.SM_SMT_RCD : SugangFixtures.SMT_RCD);
        SugangFixtures.put(r, "SMT_RCD_NM",
                seasonal ? SugangFixtures.SM_SMT_RCD_NM : SugangFixtures.SMT_RCD_NM);

        // --- 교육과정 -------------------------------------------------------------
        SugangFixtures.put(r, "CU_CD", "CUR" + c.getSaCd());
        SugangFixtures.put(r, "CU_CD_NM", c.getSaNm() + " 교육과정");
        SugangFixtures.put(r, "CU_OBJ_DIV_RCD", SugangFixtures.CU_OBJ_DIV_RCD);

        // --- 시수: 학점을 이론시수로 보고, 배정 교시가 학점보다 많으면 나머지를 실습시수로 본다 ---
        int slots = c.getSlots().size();
        int theo = c.getPnt();
        int epac = Math.max(0, slots - theo);
        SugangFixtures.put(r, "THEO_TC", theo);
        SugangFixtures.put(r, "EPAC_TC", epac);

        // --- 강의유형 / 평가 --------------------------------------------------------
        SugangFixtures.put(r, "LECT_TYPE_RCD", epac > 0 ? LECT_TYPE_MIXED : LECT_TYPE_THEORY);
        SugangFixtures.put(r, "LECT_TYPE_RCD_NM",
                epac > 0 ? LECT_TYPE_MIXED_NM : LECT_TYPE_THEORY_NM);
        SugangFixtures.put(r, "REC_SCALE_RCD", c.getPnt() == 0 ? REC_SCALE_PF : REC_SCALE_REL);
        SugangFixtures.put(r, "REC_SCALE_RCD_NM",
                c.getPnt() == 0 ? REC_SCALE_PF_NM : REC_SCALE_REL_NM);
        SugangFixtures.put(r, "EVAL_METHOD_RCD", EVAL_METHOD_RCD);

        // --- 교과목수준 -------------------------------------------------------------
        int lvl = (c.getGrade() >= 1 && c.getGrade() <= 4) ? c.getGrade() : 0;
        SugangFixtures.put(r, "SB_LVL_RCD", SB_LVL_RCD[lvl]);
        SugangFixtures.put(r, "SB_LVL_RCD_NM", SB_LVL_NM[lvl]);

        // --- 주야간 -----------------------------------------------------------------
        SugangFixtures.put(r, "DAY_NIGHT_DIV_RCD", DAY_NIGHT_DIV_RCD);
        SugangFixtures.put(r, "DAY_NIGHT_DIV_RCD_NM", DAY_NIGHT_DIV_RCD_NM);

        // --- 폐강 -------------------------------------------------------------------
        // 원본 선언이 type="undefined" 라 화면은 이 두 값을 쓰지 않는다. 신청 거부는
        // registCourse.do 의 서버 검증(CODE_CLOSED)에서만 일어난다.
        SugangFixtures.put(r, "EXP_YN", c.getExpYn());
        SugangFixtures.put(r, "EXP_RSN", c.isClosed() ? "수강인원 미달로 폐강" : "");

        // --- 나머지 플래그 -----------------------------------------------------------
        SugangFixtures.put(r, "RE_TLSN_YN_RCD", "N");
        SugangFixtures.put(r, "ORG_LEC_YN", "Y");
        SugangFixtures.put(r, "TEAM_TEACH_YN", "N");
        SugangFixtures.put(r, "LEC_EVAL_YN", "N");

        // SP_CD / SP_CD_NM / SP_OBJ_DIV_RCD(세부전공), SA_POST_DIV_RCD, LAN_DIV_RCD,
        // USE_LAN_RCD, DCL_RCD / DCL_RCD_NM, EVAL_METHOD_SUB_RCD, LEC_EVAL_SUM_YN,
        // LEC_EVAL_TYPE, V_BUTTON / G_BUTTON, VIDEO_URL 은 이 복제본에 대응 데이터가
        // 없어 blank() 가 넣어 둔 빈 문자열 그대로 나간다.
        return r;
    }

    private static String nvl(String v) {
        return (v == null) ? "" : v.trim();
    }
}
