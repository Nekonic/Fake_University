package kr.ac.woosuk.nwas.data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Repository;

import kr.ac.woosuk.nwas.nexacro.NexacroColumn;

/**
 * 수강신청 계열 화면(hak/ccr)의 <b>합성(더미) 데이터</b>.
 *
 * <p>담당 화면 5종:
 * <pre>
 *   extCcrCTlsnReqForStud    수강신청           menuSeq 6163
 *   extCcrCTlsnReqRsrvStud   예비수강신청
 *   extCcrCTlsnReqForSmApp   계절학기 수요조사
 *   extCcrCTlsnReqStudList   정규학기 개설과목조회
 *   extCcrCTlsnReqStudSmList 계절학기 개설과목조회
 * </pre>
 *
 * <p>컬럼 id / type / size 는 원본 xfdl.js 의 {@code <ColumnInfo>} 선언을 그대로 옮겼다
 * (temp/site/ui/hak/ccr/*.xfdl.js 실측). 화면 데이터셋은 useclientlayout 이 아니라
 * <b>응답 ColumnInfo 가 컬럼을 교체</b>하므로 여기 정의가 곧 화면이 보게 될 스키마다.
 *
 * <p>값은 전부 합성이다 — 실명 교원·실제 학번·실제 교과목코드는 하나도 없다.
 * 교수명은 {@link FixtureRepository#DEMO_USER_NAME "홍길동"} 계열의 가공 인명만 쓴다.
 *
 * <p><b>일부러 심어둔 데이터 특성</b>(검증 로직 실습용):
 * <ul>
 *   <li>정원이 이미 찬 과목 5개 — {@link Course#isFull()} 이 참이다.</li>
 *   <li>강의시간이 서로 겹치는 과목 쌍 다수 — {@link Course#conflictsWith(Course)}.</li>
 *   <li>폐강 과목 1개 (EXP_YN="Y").</li>
 *   <li>수강취소 불가 과목 1개 — SB_CD 가 원본 하드코딩값
 *       {@code "900113506@@@@@@@@@"} 인 채플. 원본 클라이언트가 이 코드를 문자열 비교로
 *       막는다(fn_deleteCourse). 서버는 막지 않는다 — {@code // CTF: 원본 동작 그대로}.</li>
 * </ul>
 */
@Repository
public class SugangFixtures {

    // ================================================================= 컬럼 헬퍼

    private static NexacroColumn s(String id) {
        return new NexacroColumn(id, "STRING", 32);
    }

    private static NexacroColumn s(String id, int size) {
        return new NexacroColumn(id, "STRING", size);
    }

    private static NexacroColumn d(String id, int size) {
        return new NexacroColumn(id, "BIGDECIMAL", size);
    }

    private static List<NexacroColumn> cols(NexacroColumn... c) {
        return Collections.unmodifiableList(Arrays.asList(c));
    }

    private static List<NexacroColumn> strings32(String... ids) {
        List<NexacroColumn> out = new ArrayList<>(ids.length);
        for (String id : ids) {
            out.add(s(id));
        }
        return Collections.unmodifiableList(out);
    }

    // ================================================================= 공통 데이터셋

    /**
     * ds_result — 모든 수강신청 엔드포인트의 공통 반환.
     *
     * <p>클라이언트는 {@code code != 0} 이면 {@code msg} 를 alert 하고 중단한다.
     * 즉 업무 오류는 <b>ErrorCode=0 + ds_result.code!=0</b> 의 2단 구조로 전달된다
     * (ErrorCode 를 음수로 내면 datasetloadtype=onsuccess 때문에 ds_result 자체가 로드되지 않는다).
     */
    public static final List<NexacroColumn> RESULT_COLUMNS = cols(
            new NexacroColumn("code", "INT", 4), s("msg", 32));

    /** ds_netfunnel — 화면에 ColumnInfo 가 없어 서버가 정의한다. 클라이언트는 check 만 읽는다. */
    public static final List<NexacroColumn> NETFUNNEL_COLUMNS = cols(s("check"));

    /** ds_useMacro — 화면에 ColumnInfo 가 없어 서버가 정의한다. 클라이언트는 useMacro 만 읽는다. */
    public static final List<NexacroColumn> USE_MACRO_COLUMNS = cols(s("useMacro"));

    /** ds_studInfo (수강신청 / 예비수강신청) — 10컬럼 전부 string(32). */
    public static final List<NexacroColumn> STUD_INFO_COLUMNS = strings32(
            "camDivNm", "studDivNm", "dayNgtNm", "ccrGrade", "studNo", "maxPnt",
            "studId", "yearSmtRcdNm", "minPnt", "etcInfo");

    /** ds_studTlsnInfo — 신청 한도 판정용. MIN_PNT/MAX_PNT 만 bigdecimal(16). */
    public static final List<NexacroColumn> STUD_TLSN_INFO_COLUMNS = cols(
            s("STUD_ID"), d("MIN_PNT", 16), s("STUD_DIV_RCD"), d("MAX_PNT", 16),
            s("STS_CD"), s("SMT_RCD"), s("SCH_YEAR_RCD"), s("GRADE"), s("DEPT_CD"));

    /**
     * ds_tlsnStudInfo — 학적 상세 27컬럼 + DOBL_CD3/DOBL_NM3.
     *
     * <p>원본 화면의 {@code edt_major4} BindItem 이 ColumnInfo 에 없는 {@code DOBL_NM3} 를
     * 참조한다(원본 결함). 응답 ColumnInfo 가 컬럼을 교체하므로 여기서 두 컬럼을 더 실어주면
     * 제4전공 칸이 채워진다.
     */
    public static final List<NexacroColumn> TLSN_STUD_INFO_COLUMNS = cols(
            s("STUD_ID"), d("NGRADE", 16), s("MINO_CD"), s("USA_CD"), s("SA_CD"),
            s("STAT_RCD"), s("TRK_NM"), s("DOBL_CD2"), s("DOBL_CD1"), s("STUD_DIV_NM"),
            s("DAY_NIGHT_DIV_RCD"), s("COLG_CD"), s("CLASS_RCD"), s("SA_NM"), s("MINO_NM"),
            s("CAMPUS_DIV_NM"), s("STUD_DIV_RCD"), s("DEP_NM"), s("COLG_NM"), d("GRADE", 16),
            s("DAY_NIGHT_DIV_NM"), s("STUD_NO"), d("PROC_RSLT_YEAR", 16), s("CAMPUS_DIV_RCD"),
            s("DOBL_NM2"), s("REP_NM_KR"), s("DOBL_NM1"),
            s("DOBL_CD3"), s("DOBL_NM3"));

    /** ds_yearSmtRcd (수강신청 / 예비수강 / 계절수요조사) — 4컬럼. */
    public static final List<NexacroColumn> YEAR_SMT_RCD_COLUMNS = strings32(
            "SMT_RCD_NM", "SMT_RCD", "SCH_YEAR_RCD", "SCH_YEAR_NM");

    /** ds_openDept — 개설학과 콤보 소스. */
    public static final List<NexacroColumn> OPEN_DEPT_COLUMNS = cols(
            s("CD"), d("rowListNum", 8), s("rowCheck"), s("CD_NM"), s("CAMPUS_DIV_RCD"));

    /** ds_academic — 학년 콤보 소스. */
    public static final List<NexacroColumn> ACADEMIC_COLUMNS = cols(
            s("CD"), d("rowListNum", 8), s("rowCheck"), s("CD_NM"));

    /**
     * ds_studInfo — {@code ExtCsrShregAdd/extCsrStudInfoList.do} 의 유일한 반환.
     * 원본 {@code ui/hak/csr/extCsrStudInfo.xfdl.js} 의 {@code ds_stud} 선언 그대로 9컬럼이다.
     *
     * <p>outds 가 {@code ds_stud=ds_studInfo} 이므로 <b>응답 Dataset id 는 ds_studInfo</b> 다
     * (클라이언트는 outds 문자열의 우변으로 매칭한다).
     */
    public static final List<NexacroColumn> CSR_STUD_INFO_COLUMNS = strings32(
            "studId", "studNo", "strStudId", "strStud", "strDept", "strCourse",
            "strRemark", "strPhoto", "strStudNo");

    /**
     * ds_tlsnTimeTable — 요일×교시 <b>매트릭스</b>(리스트가 아니다). 1행 = 1교시.
     *
     * <p>그리드 바인딩: col0=LTT, col1..col7 = W1(월)..W7(일), col8 = W0("주" 칸).
     * 별도 정렬 로직이 없으므로 서버가 LTT 오름차순으로 내려줘야 한다.
     */
    public static final List<NexacroColumn> TIME_TABLE_COLUMNS = cols(
            d("rowListNum", 8), s("rowCheck"), d("LTT", 16),
            s("W0"), s("W1"), s("W2"), s("W3"), s("W4"), s("W5"), s("W6"), s("W7"));

    private static List<NexacroColumn> tlsnReqList(NexacroColumn reColumn) {
        return cols(
                s("STUD_ID"), s("DIVCLS_CD"), s("rowCheck"), s("TLSNER_DIV_RCD_NM"),
                d("TLSN_CNT", 16), s("CMP_DIV_RCD"), s("CLASSROOM_NM"), s("APPLY_DTHR"),
                d("rowListNum", 8), s("SB_OBJ_DIV_RCD"), d("PNT", 16), s("DIVCLS_SHORT_NM"),
                s("CANCEL_DTHR"), s("SB_CD"), s("DIVCLS_NM"), s("SB_CD_NM"), s("CANCEL_BUTTON"),
                s("TLSN_REF_KEY"), s("EXP_YN"), s("TLSN_DIV_RCD_NM"), s("CLASSTIME_NM"),
                reColumn,
                s("TLSN_DIV_RCD"), s("REF_KEY"), s("CMP_DIV_RCD_NM"), s("TLSNER_DIV_RCD"),
                s("PROF_NM"), s("PRT_ORD"));
    }

    /** ds_tlsnReqList (수강신청) — 28컬럼. 재수강 컬럼이 RE_TLSN_SB_CD_NM. */
    public static final List<NexacroColumn> TLSN_REQ_LIST_COLUMNS =
            tlsnReqList(s("RE_TLSN_SB_CD_NM", 100));

    /** ds_tlsnReqList (예비수강신청) — 28컬럼. 재수강 컬럼만 RE_NM 으로 다르다. */
    public static final List<NexacroColumn> RSRV_TLSN_REQ_LIST_COLUMNS =
            tlsnReqList(s("RE_NM"));

    /** ds_list (예비수강신청 좌측 '학점 이수 내역' 그리드) — 14컬럼. */
    public static final List<NexacroColumn> PNT_LIST_COLUMNS = cols(
            s("rowCheck"), d("rowListNum", 8), s("studId"), s("studNo"), s("studNm"),
            s("spDivRcd"), s("kindRcdNm"), s("saCd"), s("saNm"), s("aplyYearRcdNm"),
            s("cmpDivRcdNm"), s("cmpDivRcd"), d("cmpVl", 16),
            new NexacroColumn("getPnt", "FLOAT", 4));

    /**
     * ds_studInfo (계절학기 수요조사) — 이름만 같고 스키마가 완전히 다르다.
     * ds_tlsnStudInfo 27컬럼 + YEAR_SMT_RCD_NM. 여기에도 DOBL_CD3/DOBL_NM3 를 더한다.
     */
    public static final List<NexacroColumn> SM_STUD_INFO_COLUMNS = cols(
            s("STUD_ID"), d("NGRADE", 16), s("MINO_CD"), s("USA_CD"), s("SA_CD"),
            s("STAT_RCD"), s("TRK_NM"), s("DOBL_CD2"), s("DOBL_CD1"), s("STUD_DIV_NM"),
            s("DAY_NIGHT_DIV_RCD"), s("COLG_CD"), s("CLASS_RCD"), s("SA_NM"), s("MINO_NM"),
            s("CAMPUS_DIV_NM"), s("STUD_DIV_RCD"), s("DEP_NM"), s("COLG_NM"), d("GRADE", 16),
            s("DAY_NIGHT_DIV_NM"), s("STUD_NO"), d("PROC_RSLT_YEAR", 16), s("YEAR_SMT_RCD_NM"),
            s("CAMPUS_DIV_RCD"), s("DOBL_NM2"), s("REP_NM_KR"), s("DOBL_NM1"),
            s("DOBL_CD3"), s("DOBL_NM3"));

    /** ds_list (계절학기 수요조사 개설목록) — 23컬럼. */
    public static final List<NexacroColumn> SM_OPEN_LIST_COLUMNS = cols(
            s("SA_NM"), s("SB_CD"), s("SA_CD"), d("EPAC_TC", 16), s("SMT_RCD_NM"),
            s("CU_OBJ_DIV_RCD"), s("rowCheck"), s("BUTTON"), s("SCH_YEAR_RCD"), s("CMP_DIV_RCD"),
            d("THEO_TC", 16), d("NEED_DIVCLS_NUM", 16), d("rowListNum", 8), s("CMP_DIV_NM"),
            s("SB_OBJ_DIV_RCD"), s("CU_CD"), s("SCH_YEAR_RCD_NM"), d("PNT", 16), s("SMT_RCD"),
            s("CNFM_YN"), s("SA_OBJ_DIV_RCD"), s("REMARK"), s("SB_NM"));

    /** ds_reqList (계절학기 수요조사 신청내역) — 20컬럼 = 개설목록에서 3컬럼 제외. */
    public static final List<NexacroColumn> SM_REQ_LIST_COLUMNS = cols(
            s("SA_NM"), s("SB_CD"), s("SA_CD"), d("EPAC_TC", 16), s("SMT_RCD_NM"),
            s("CU_OBJ_DIV_RCD"), s("rowCheck"), s("BUTTON"), s("SCH_YEAR_RCD"), s("CMP_DIV_RCD"),
            d("THEO_TC", 16), d("rowListNum", 8), s("CMP_DIV_NM"), s("SB_OBJ_DIV_RCD"),
            s("CU_CD"), s("SCH_YEAR_RCD_NM"), d("PNT", 16), s("SMT_RCD"), s("SA_OBJ_DIV_RCD"),
            s("SB_NM"));

    /** ds_studInfo (개설과목조회 2종) — 6컬럼. */
    public static final List<NexacroColumn> LIST_STUD_INFO_COLUMNS = strings32(
            "ccrGrade", "studNo", "maxPnt", "studId", "yearSmtRcdNm", "minPnt");

    /** ds_yearSmtRcd (개설과목조회 2종) — 14컬럼. 다른 화면과 스키마가 다르다. */
    public static final List<NexacroColumn> LIST_YEAR_SMT_COLUMNS = cols(
            d("ORD", 16), s("BEF_DT"), s("SMT_NM"), s("BEG_DT"), s("SYYYY"), s("SMONTH"),
            s("SCH_YEAR_NM"), s("SDD"), s("END_TIME"), s("YEAR"), s("ST_TIME"), s("SMT"),
            s("END_DT"), s("SSYSDATE"));

    // ================================================================= 합성 상수

    /**
     * 학년도 코드 체계. 원본 {@code gfn_getYearSmtInfo('CCR')} 이 기본값으로 만드는 형식이
     * {@code "CA006" + 연도} / {@code CA00390}(1학기) · {@code CA00392}(2학기) 다.
     */
    public static final String SCH_YEAR_RCD = "CA006" + FixtureRepository.CUR_YEAR;
    public static final String SCH_YEAR_NM = FixtureRepository.CUR_YEAR + "학년도";
    /** 정규학기(2학기). */
    public static final String SMT_RCD = "CA00392";
    public static final String SMT_RCD_NM = FixtureRepository.CUR_SMT_NM;
    /** 계절학기(동계). */
    public static final String SM_SMT_RCD = "CA00393";
    public static final String SM_SMT_RCD_NM = "동계계절학기";

    /** 캠퍼스 구분. 화면 라디오의 innerdataset 하드코딩값(CA02401=전주 / CA02402=진천). */
    public static final String CAMPUS_DIV_RCD = "CA02401";
    public static final String CAMPUS_DIV_NM = "전주";

    /** 최소/최대 신청학점. 서버가 registCourse 에서 재검증한다. */
    public static final int MIN_PNT = 12;
    public static final int MAX_PNT = 21;

    /** 계절학기 수요조사 최대 신청 과목수. 클라이언트도 같은 값을 선검증한다. */
    public static final int SM_MAX_COURSE = 3;

    /** 개설강좌 오브젝트 구분 코드(복합키의 뒷자리). */
    public static final String SB_OBJ_DIV_RCD = "CB00101";
    public static final String SA_OBJ_DIV_RCD = "CD00101";
    public static final String CU_OBJ_DIV_RCD = "CB00201";

    /**
     * 원본 클라이언트가 수강취소를 하드코딩으로 막는 교과목코드.
     * SB_CD 는 코드(9자리) + 오브젝트구분(@ 9개) 복합키다.
     */
    public static final String NO_CANCEL_SB_CD = "900113506@@@@@@@@@";

    /** 요일 표기. 인덱스 = W 컬럼 번호(1=월 … 7=일). */
    private static final String[] DAY_NAMES = {"", "월", "화", "수", "목", "금", "토", "일"};

    /** 시간표 그리드에 출력할 교시 범위. */
    public static final int FIRST_PERIOD = 1;
    public static final int LAST_PERIOD = 9;

    // ================================================================= 코드 테이블

    /** 이수구분 코드 → 명칭. */
    private static final Map<String, String> CMP_DIV = mapOf(
            "CA00810", "전공필수",
            "CA00811", "전공선택",
            "CA00820", "교양필수",
            "CA00821", "교양선택",
            "CA00830", "교직",
            "CA00840", "자유선택");

    /** 학사부서(개설학과) 코드 → 명칭. */
    private static final Map<String, String> DEPT = mapOf(
            "0001", "교양학부",
            "0401", "컴퓨터소프트웨어공학과",
            "0402", "정보보안학과",
            "0403", "전기전자공학과",
            "0501", "간호학과",
            "0601", "경영학과");

    private static Map<String, String> mapOf(String... kv) {
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            m.put(kv[i], kv[i + 1]);
        }
        return Collections.unmodifiableMap(m);
    }

    public static String cmpDivNm(String cmpDivRcd) {
        return CMP_DIV.getOrDefault(cmpDivRcd, "");
    }

    public static String deptNm(String saCd) {
        return DEPT.getOrDefault(saCd, "");
    }

    // ================================================================= 개설강좌 테이블

    /**
     * 개설강좌 원본 표.
     * {@code 교과목코드|교과목명|분반|학점|담당교수|강의시간|강의실|이수구분코드|학년|정원|신청인원|폐강|학사부서}
     *
     * <p>강의시간은 {@code 요일교시[,교시…]} 를 공백으로 나열한다(예 {@code "월5,6 수5"}).
     * 뒤 주석의 "충돌" 표시는 시간표 중복 검증을 실습하기 위해 <b>일부러 겹쳐 둔</b> 조합이다.
     */
    private static final String[] COURSE_TABLE = {
            // --- 컴퓨터소프트웨어공학과 전공 -------------------------------------------
            "CSE1001|컴퓨터개론|001|3|김철수|월1,2 수2|공학관501|CA00810|1|60|45|N|0401",
            "CSE1002|프로그래밍기초|001|3|이영희|화3,4 목3|공학관502|CA00810|1|60|60|N|0401",  // 정원 마감
            "CSE1002|프로그래밍기초|002|3|박민수|월3,4 수3|공학관502|CA00810|1|60|18|N|0401",
            "CSE2001|자료구조|001|3|최지은|월5,6 수5|공학관503|CA00810|2|50|49|N|0401",
            "CSE2001|자료구조|002|3|정하늘|화5,6 목5|공학관503|CA00810|2|50|50|N|0401",        // 정원 마감
            "CSE2002|이산수학|001|3|강도현|월5,6 금3|공학관504|CA00811|2|45|20|N|0401",        // 자료구조001 과 월5,6 충돌
            "CSE2003|객체지향프로그래밍|001|3|윤서연|화1,2 목1|공학관505|CA00810|2|55|31|N|0401",
            "CSE3001|알고리즘|001|3|김철수|수6,7 금5,6|공학관501|CA00810|3|50|38|N|0401",
            "CSE3002|운영체제|001|3|임재현|화6,7 목6|공학관502|CA00810|3|50|27|N|0401",
            "CSE3003|데이터베이스|001|3|한소영|월7,8 수7|공학관503|CA00810|3|50|44|N|0401",
            "CSE3004|컴퓨터네트워크|001|3|오준호|화7,8 목7|공학관504|CA00811|3|45|22|N|0401",
            "CSE3005|소프트웨어공학|001|3|배수진|금1,2,3|공학관505|CA00811|3|45|15|N|0401",
            "CSE4001|캡스톤디자인1|001|3|김철수|목8,9|공학관601|CA00810|4|40|26|N|0401",
            "CSE4002|인공지능개론|001|3|이영희|수1,2 금4|공학관602|CA00811|4|40|33|N|0401",     // 채플(수1) 충돌
            "CSE4003|정보보호개론|001|3|서지훈|월9 수9|공학관603|CA00811|4|40|9|N|0401",
            "CSE4004|모바일프로그래밍|001|3|노은빈|화9 목9|공학관604|CA00811|4|40|4|Y|0401",     // 폐강
            // --- 정보보안학과 -----------------------------------------------------------
            "ISE2001|시스템보안|001|3|서지훈|월3,4|정보관201|CA00810|2|40|21|N|0402",           // 프로그래밍기초002 충돌
            "ISE2002|암호학|001|3|문가영|화3,4|정보관202|CA00811|2|40|17|N|0402",              // 프로그래밍기초001 충돌
            "ISE3001|네트워크보안|001|3|조성민|수3,4|정보관203|CA00810|3|40|25|N|0402",
            "ISE3002|디지털포렌식|001|3|서지훈|목3,4|정보관204|CA00811|3|30|30|N|0402",         // 정원 마감
            // --- 전기전자공학과 ---------------------------------------------------------
            "EEE1001|회로이론|001|3|유태경|월1,2|공학관301|CA00810|1|50|30|N|0403",            // 컴퓨터개론 충돌
            "EEE2001|전자기학|001|3|신아름|화1,2|공학관302|CA00810|2|50|28|N|0403",            // 객체지향 충돌
            "EEE2002|디지털논리회로|001|3|유태경|수1,2|공학관303|CA00810|2|50|35|N|0403",       // 채플/인공지능 충돌
            // --- 간호학과 ---------------------------------------------------------------
            "NUR2001|기본간호학|001|3|백지원|월2,3|의료관101|CA00810|2|60|52|N|0501",
            "NUR2002|성인간호학1|001|3|남궁현|화2,3|의료관102|CA00810|2|60|48|N|0501",
            "NUR3001|지역사회간호학|001|2|백지원|수2,3|의료관103|CA00811|3|60|33|N|0501",
            // --- 경영학과 ---------------------------------------------------------------
            "BUS1001|경영학원론|001|3|곽윤아|월4,5|경상관201|CA00810|1|70|61|N|0601",
            "BUS2001|회계원리|001|3|하준서|화4,5|경상관202|CA00810|2|70|55|N|0601",
            "BUS2002|마케팅원론|001|3|곽윤아|수4,5|경상관203|CA00811|2|70|40|N|0601",
            "BUS3001|재무관리|001|3|하준서|목4,5|경상관204|CA00811|3|60|29|N|0601",
            // --- 교양필수 ---------------------------------------------------------------
            // 채플은 SB_CD 가 원본 하드코딩값이라 클라이언트가 수강취소를 막는다.
            NO_CANCEL_SB_CD + "|채플|001|0|정승화|수1|대학교회|CA00820|1|500|320|N|0001",
            "GEN1001|대학생활과진로|001|1|진예린|월1|교양관101|CA00820|1|120|97|N|0001",
            "GEN1002|실용영어1|001|2|김하나|화1|교양관102|CA00820|1|100|100|N|0001",           // 정원 마감
            "GEN1003|글쓰기와의사소통|001|2|문지훈|목1|교양관103|CA00820|1|100|72|N|0001",      // 객체지향(목1) 충돌
            "GEN1004|소프트웨어와컴퓨팅사고|001|2|남우현|금1|교양관104|CA00820|1|100|54|N|0001", // 소프트웨어공학 충돌
            // --- 교양선택 ---------------------------------------------------------------
            "GEL2001|현대사회와윤리|001|2|홍지수|월6|교양관201|CA00821|2|80|41|N|0001",         // 자료구조001 충돌
            "GEL2002|세계문화의이해|001|2|표준혁|화6|교양관202|CA00821|2|80|39|N|0001",         // 운영체제 충돌
            "GEL2003|음악의이해|001|2|심다인|수6|교양관203|CA00821|2|80|66|N|0001",            // 알고리즘 충돌
            "GEL2004|스포츠와건강|001|1|도재영|목6|체육관|CA00821|2|80|77|N|0001",             // 운영체제 충돌
            "GEL2005|심리학의이해|001|2|여진솔|금6|교양관205|CA00821|2|100|100|N|0001",        // 정원 마감 + 알고리즘 충돌
            "GEL2006|창업과경영|001|2|하준서|월8|교양관206|CA00821|3|80|23|N|0001",            // 데이터베이스 충돌
            "GEL2007|환경과지속가능발전|001|2|구본희|화8|교양관207|CA00821|3|80|18|N|0001",     // 컴퓨터네트워크 충돌
            "GEL2008|미디어리터러시|001|2|방시현|수8|교양관208|CA00821|3|80|31|N|0001",
            // --- 교직 -------------------------------------------------------------------
            "EDU2001|교육학개론|001|2|우성재|월9|사범관101|CA00830|2|40|19|N|0001",            // 정보보호개론 충돌
            "EDU2002|교육심리|001|2|천유나|화9|사범관102|CA00830|2|40|12|N|0001",
            "EDU2003|교육사회|001|2|우성재|수9|사범관103|CA00830|3|40|8|N|0001",               // 정보보호개론 충돌
            // --- 자유선택 ---------------------------------------------------------------
            "FRE1001|봉사와나눔|001|1|사공민|금9|학생회관|CA00840|1|150|88|N|0001",
            "FRE2001|현장실습|001|3|여진솔|금7,8|산학관201|CA00840|3|60|14|N|0001",
            "FRE2002|대학생리더십|001|1|진예린|목8|학생회관|CA00840|2|100|45|N|0001",          // 캡스톤디자인1 충돌
            "FRE3001|취업준비전략|001|2|사공민|금4,5|산학관202|CA00840|4|100|63|N|0001",

            // ===================================================================
            // 아래는 탭 서브폼 개설과목 목록(CourseCatalog.openList)을 위해 뒤에 덧붙인 행이다.
            // REF_KEY 가 인덱스 기반(OPN+학년도+2+순번)이라 <b>반드시 끝에만 추가</b>해야 한다.
            // 중간에 끼워 넣으면 seedRegular()/seedReserve() 의 인덱스와 이미 발급된 REF_KEY 가
            // 통째로 밀린다.
            // ===================================================================
            // --- 교양필수 추가분 (총 8과목) ---------------------------------------------
            "GEN1005|실용영어2|001|2|김하나|목2|교양관102|CA00820|1|100|88|N|0001",
            "GEN1006|자아와비전|001|1|진예린|화2|교양관105|CA00820|1|120|120|N|0001",         // 정원 마감 + 성인간호학1 충돌
            "GEN1007|한국사의이해|001|2|문지훈|금2|교양관103|CA00820|1|100|64|N|0001",
            // --- 교양선택 추가분 (총 20과목) --------------------------------------------
            "GEL2009|영화로보는세계사|001|2|표준혁|목8|교양관209|CA00821|2|80|29|N|0001",      // 캡스톤디자인1 충돌
            "GEL2010|과학기술과사회|001|2|구본희|금8|교양관210|CA00821|2|80|35|N|0001",       // 현장실습 충돌
            "GEL2011|생활속의법률|001|2|여진솔|월7|교양관211|CA00821|3|80|80|N|0001",         // 정원 마감 + 데이터베이스 충돌
            "GEL2012|경제학의이해|001|2|하준서|화7|교양관212|CA00821|3|80|44|N|0001",         // 컴퓨터네트워크 충돌
            "GEL2013|철학의이해|001|2|홍지수|수7|교양관213|CA00821|2|80|21|N|0001",           // 데이터베이스 충돌
            "GEL2014|고전읽기|001|2|심다인|목7|교양관214|CA00821|2|80|13|N|0001",             // 컴퓨터네트워크 충돌
            "GEL2015|디자인씽킹|001|2|방시현|금5|교양관215|CA00821|3|60|58|N|0001",           // 알고리즘 충돌
            "GEL2016|통계와데이터해석|001|3|남우현|월5,6|교양관216|CA00821|3|60|27|N|0001",    // 자료구조001 충돌
            "GEL2017|의사결정과협상|001|2|곽윤아|화5|교양관217|CA00821|4|60|19|N|0001",       // 자료구조002 충돌
            "GEL2018|기후변화와에너지|001|2|도재영|수5|교양관218|CA00821|4|60|11|N|0001",     // 자료구조001 충돌
            "GEL2019|한국문학산책|001|2|문지훈|목5|교양관219|CA00821|4|60|37|N|0001",         // 자료구조002 충돌
            "GEL2020|글로벌매너와소통|001|1|김하나|금2|교양관220|CA00821|1|100|72|N|0001",     // 한국사의이해 충돌
            // --- 교직 추가분 (총 6과목) --------------------------------------------------
            "EDU2004|교육과정|001|2|천유나|목9|사범관104|CA00830|3|40|15|N|0001",
            "EDU3001|교육평가|001|2|우성재|금9|사범관105|CA00830|4|40|40|N|0001",             // 정원 마감 + 봉사와나눔 충돌
            "EDU3002|교육방법및교육공학|001|2|천유나|월8|사범관106|CA00830|4|40|7|N|0001",     // 창업과경영 충돌
            // --- 자유선택 추가분 (총 8과목) ----------------------------------------------
            "FRE1002|자기주도학습설계|001|1|사공민|화8|학생회관|CA00840|1|150|66|N|0001",      // 환경과지속가능발전 충돌
            "FRE2003|해외문화탐방|001|2|진예린|수8|산학관203|CA00840|2|80|24|N|0001",         // 미디어리터러시 충돌
            "FRE3002|캡스톤포트폴리오|001|1|여진솔|목9|산학관204|CA00840|4|80|31|N|0001",      // 교육과정 충돌
            "FRE3003|산업체현장이해|001|2|사공민|금7|산학관205|CA00840|3|80|80|N|0001"        // 정원 마감 + 현장실습 충돌
    };

    private static final List<Course> COURSES = Collections.unmodifiableList(buildCourses());
    private static final Map<String, Course> COURSE_BY_REF_KEY = indexByRefKey(COURSES);

    private static List<Course> buildCourses() {
        List<Course> out = new ArrayList<>(COURSE_TABLE.length);
        int idx = 0;
        for (String line : COURSE_TABLE) {
            String[] f = line.split("\\|", -1);
            idx++;
            out.add(new Course(
                    String.format("OPN%s%s%03d", FixtureRepository.CUR_YEAR, "2", idx),
                    f[0], f[1], f[2], Integer.parseInt(f[3]), f[4], f[5], f[6], f[7],
                    Integer.parseInt(f[8]), Integer.parseInt(f[9]), Integer.parseInt(f[10]),
                    f[11], f[12], idx));
        }
        return out;
    }

    private static Map<String, Course> indexByRefKey(List<Course> courses) {
        Map<String, Course> m = new LinkedHashMap<>();
        for (Course c : courses) {
            m.put(c.getRefKey(), c);
        }
        return Collections.unmodifiableMap(m);
    }

    /**
     * 개설강좌 전체(72과목 — 전공 30 / 교양필수 8 / 교양선택 20 / 교직 6 / 자유선택 8). 불변이다.
     *
     * <p>탭 서브폼 개설과목 목록({@link CourseCatalog})과 신청/취소가 <b>같은 이 표</b>를 본다.
     * 목록에서 읽은 REF_KEY 로 registCourse 를 부르면 그대로 신청된다.
     */
    public List<Course> courses() {
        return COURSES;
    }

    /** refKey 로 개설강좌 1건 조회. 없으면 null. */
    public Course findByRefKey(String refKey) {
        return (refKey == null) ? null : COURSE_BY_REF_KEY.get(refKey);
    }

    /** 초기 신청내역(수강신청) 시드 — 화면이 처음부터 비어 있지 않도록. */
    public List<Course> seedRegular() {
        return Arrays.asList(
                COURSES.get(30),  // 채플 (수강취소 불가 실습용)
                COURSES.get(3),   // 자료구조 001
                COURSES.get(9));  // 데이터베이스 001
    }

    /** 초기 신청내역(예비수강신청) 시드. */
    public List<Course> seedReserve() {
        return Arrays.asList(
                COURSES.get(7),   // 알고리즘 001
                COURSES.get(8));  // 운영체제 001
    }

    /** 재수강으로 표시할 시드 과목의 refKey → 재수강 과목명. */
    public Map<String, String> seedReTlsn() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put(COURSES.get(3).getRefKey(),
                "자료구조 (" + (Integer.parseInt(FixtureRepository.CUR_YEAR) - 1) + "학년도 1학기)");
        return m;
    }

    // ================================================================= 개설강좌 모델

    /**
     * 개설강좌 1건. 원본 ds_tlsnReqList / 탭 서브폼 개설목록의 컬럼을 만들어내는 원천 데이터다.
     *
     * <p>불변이며 세션에 담기지 않는다(세션에는 refKey 만 담는다).
     */
    public static final class Course {

        private final String refKey;
        private final String sbCd;
        private final String sbNm;
        private final String divclsCd;
        private final int pnt;
        private final String profNm;
        private final String classtimeNm;
        private final String classroomNm;
        private final String cmpDivRcd;
        private final int grade;
        private final int capacity;
        private final int enrolled;
        private final String expYn;
        private final String saCd;
        private final int prtOrd;
        private final List<int[]> slots;

        Course(String refKey, String sbCd, String sbNm, String divclsCd, int pnt, String profNm,
               String classtime, String classroomNm, String cmpDivRcd, int grade,
               int capacity, int enrolled, String expYn, String saCd, int prtOrd) {
            this.refKey = refKey;
            this.sbCd = sbCd;
            this.sbNm = sbNm;
            this.divclsCd = divclsCd;
            this.pnt = pnt;
            this.profNm = profNm;
            this.classtimeNm = classtime;
            this.classroomNm = classroomNm;
            this.cmpDivRcd = cmpDivRcd;
            this.grade = grade;
            this.capacity = capacity;
            this.enrolled = enrolled;
            this.expYn = expYn;
            this.saCd = saCd;
            this.prtOrd = prtOrd;
            this.slots = Collections.unmodifiableList(parseSlots(classtime));
        }

        /** {@code "월5,6 수5"} → {@code [[1,5],[1,6],[3,5]]} (요일 1=월 … 7=일). */
        private static List<int[]> parseSlots(String classtime) {
            List<int[]> out = new ArrayList<>();
            if (classtime == null || classtime.trim().isEmpty()) {
                return out;
            }
            for (String token : classtime.trim().split("\\s+")) {
                if (token.isEmpty()) {
                    continue;
                }
                int day = dayOf(token.charAt(0));
                if (day < 0) {
                    continue;
                }
                for (String p : token.substring(1).split(",")) {
                    String t = p.trim();
                    if (t.isEmpty()) {
                        continue;
                    }
                    try {
                        out.add(new int[]{day, Integer.parseInt(t)});
                    } catch (NumberFormatException ignore) {
                        // 형식이 깨진 항목은 조용히 버린다(픽스처 오타 방어).
                    }
                }
            }
            return out;
        }

        private static int dayOf(char c) {
            for (int i = 1; i < DAY_NAMES.length; i++) {
                if (DAY_NAMES[i].charAt(0) == c) {
                    return i;
                }
            }
            return -1;
        }

        public String getRefKey() {
            return refKey;
        }

        public String getSbCd() {
            return sbCd;
        }

        public String getSbNm() {
            return sbNm;
        }

        public String getDivclsCd() {
            return divclsCd;
        }

        public int getPnt() {
            return pnt;
        }

        public String getProfNm() {
            return profNm;
        }

        public String getClasstimeNm() {
            return classtimeNm;
        }

        public String getClassroomNm() {
            return classroomNm;
        }

        public String getCmpDivRcd() {
            return cmpDivRcd;
        }

        public String getCmpDivRcdNm() {
            return cmpDivNm(cmpDivRcd);
        }

        public int getGrade() {
            return grade;
        }

        public int getCapacity() {
            return capacity;
        }

        public int getEnrolled() {
            return enrolled;
        }

        public String getExpYn() {
            return expYn;
        }

        public String getSaCd() {
            return saCd;
        }

        public String getSaNm() {
            return deptNm(saCd);
        }

        public int getPrtOrd() {
            return prtOrd;
        }

        /** 요일/교시 쌍 목록. 각 원소는 {@code [요일(1=월), 교시]}. */
        public List<int[]> getSlots() {
            return slots;
        }

        /** 픽스처상 이미 정원이 찬 강좌인가. */
        public boolean isFull() {
            return enrolled >= capacity;
        }

        /** 폐강 강좌인가. */
        public boolean isClosed() {
            return "Y".equals(expYn);
        }

        /** 강의시간이 한 교시라도 겹치는가. */
        public boolean conflictsWith(Course other) {
            if (other == null) {
                return false;
            }
            for (int[] a : slots) {
                for (int[] b : other.slots) {
                    if (a[0] == b[0] && a[1] == b[1]) {
                        return true;
                    }
                }
            }
            return false;
        }

        /** 겹치는 첫 교시의 사람이 읽는 표기(예 {@code "월5교시"}). 없으면 빈 문자열. */
        public String firstConflictLabel(Course other) {
            if (other == null) {
                return "";
            }
            for (int[] a : slots) {
                for (int[] b : other.slots) {
                    if (a[0] == b[0] && a[1] == b[1]) {
                        return DAY_NAMES[a[0]] + a[1] + "교시";
                    }
                }
            }
            return "";
        }

        @Override
        public String toString() {
            return "Course{" + refKey + " " + sbCd + " " + sbNm + "-" + divclsCd + "}";
        }
    }

    // ================================================================= 계절학기 수요조사

    /**
     * 계절학기 수요조사 개설과목 표.
     * {@code 학사부서코드|교과목코드|교과목명|교과과정코드|학점|이론시간|실습시간|이수구분코드|분반소요수|확정여부|비고}
     */
    private static final String[] SM_TABLE = {
            "0401|CSE2001|자료구조|CU2026S01|3|3|0|CA00810|1|Y|계절학기 개설 확정",
            "0401|CSE3003|데이터베이스|CU2026S02|3|3|0|CA00810|1|N|",
            "0401|CSE2003|객체지향프로그래밍|CU2026S03|3|2|2|CA00810|1|N|실습실 배정 예정",
            "0402|ISE2002|암호학|CU2026S04|3|3|0|CA00811|1|N|",
            "0601|BUS2001|회계원리|CU2026S05|3|3|0|CA00810|1|Y|계절학기 개설 확정",
            "0001|GEN1002|실용영어1|CU2026S06|2|2|0|CA00820|2|Y|수요 초과로 2분반 예정",
            "0001|GEL2005|심리학의이해|CU2026S07|2|2|0|CA00821|1|N|",
            "0403|EEE1001|회로이론|CU2026S08|3|3|0|CA00810|1|N|",
            "0501|NUR2001|기본간호학|CU2026S09|3|2|2|CA00810|1|N|실습 포함",
            "0601|BUS2002|마케팅원론|CU2026S10|3|3|0|CA00811|1|N|"
    };

    private static final List<SmCourse> SM_COURSES = Collections.unmodifiableList(buildSmCourses());

    private static List<SmCourse> buildSmCourses() {
        List<SmCourse> out = new ArrayList<>(SM_TABLE.length);
        int idx = 0;
        for (String line : SM_TABLE) {
            String[] f = line.split("\\|", -1);
            idx++;
            out.add(new SmCourse(f[0], f[1], f[2], f[3], Integer.parseInt(f[4]),
                    Integer.parseInt(f[5]), Integer.parseInt(f[6]), f[7],
                    Integer.parseInt(f[8]), f[9], f[10], idx));
        }
        return out;
    }

    /** 계절학기 수요조사 개설과목 전체(10과목). */
    public List<SmCourse> smCourses() {
        return SM_COURSES;
    }

    /** 복합키(saCd/saObjDivRcd/sbCd/sbObjDivRcd/cuCd/cuObjDivRcd)로 1건 조회. 없으면 null. */
    public SmCourse findSmCourse(String saCd, String saObjDivRcd, String sbCd,
                                 String sbObjDivRcd, String cuCd, String cuObjDivRcd) {
        for (SmCourse c : SM_COURSES) {
            if (c.getSaCd().equals(saCd)
                    && SA_OBJ_DIV_RCD.equals(nvl(saObjDivRcd, SA_OBJ_DIV_RCD))
                    && c.getSbCd().equals(sbCd)
                    && SB_OBJ_DIV_RCD.equals(nvl(sbObjDivRcd, SB_OBJ_DIV_RCD))
                    && c.getCuCd().equals(cuCd)
                    && CU_OBJ_DIV_RCD.equals(nvl(cuObjDivRcd, CU_OBJ_DIV_RCD))) {
                return c;
            }
        }
        return null;
    }

    /** 계절학기 신청 식별자(복합키 6개를 이어붙인 세션 키). */
    public SmCourse findSmCourseByKey(String compositeKey) {
        for (SmCourse c : SM_COURSES) {
            if (c.key().equals(compositeKey)) {
                return c;
            }
        }
        return null;
    }

    private static String nvl(String v, String def) {
        return (v == null || v.isEmpty()) ? def : v;
    }

    /** 계절학기 수요조사 개설과목 1건. */
    public static final class SmCourse implements Serializable {

        private static final long serialVersionUID = 1L;

        private final String saCd;
        private final String sbCd;
        private final String sbNm;
        private final String cuCd;
        private final int pnt;
        private final int theoTc;
        private final int epacTc;
        private final String cmpDivRcd;
        private final int needDivclsNum;
        private final String cnfmYn;
        private final String remark;
        private final int prtOrd;

        SmCourse(String saCd, String sbCd, String sbNm, String cuCd, int pnt, int theoTc,
                 int epacTc, String cmpDivRcd, int needDivclsNum, String cnfmYn,
                 String remark, int prtOrd) {
            this.saCd = saCd;
            this.sbCd = sbCd;
            this.sbNm = sbNm;
            this.cuCd = cuCd;
            this.pnt = pnt;
            this.theoTc = theoTc;
            this.epacTc = epacTc;
            this.cmpDivRcd = cmpDivRcd;
            this.needDivclsNum = needDivclsNum;
            this.cnfmYn = cnfmYn;
            this.remark = remark;
            this.prtOrd = prtOrd;
        }

        public String getSaCd() {
            return saCd;
        }

        public String getSaNm() {
            return deptNm(saCd);
        }

        public String getSbCd() {
            return sbCd;
        }

        public String getSbNm() {
            return sbNm;
        }

        public String getCuCd() {
            return cuCd;
        }

        public int getPnt() {
            return pnt;
        }

        public int getTheoTc() {
            return theoTc;
        }

        public int getEpacTc() {
            return epacTc;
        }

        public String getCmpDivRcd() {
            return cmpDivRcd;
        }

        public String getCmpDivNm() {
            return cmpDivNm(cmpDivRcd);
        }

        public int getNeedDivclsNum() {
            return needDivclsNum;
        }

        public String getCnfmYn() {
            return cnfmYn;
        }

        public String getRemark() {
            return remark;
        }

        public int getPrtOrd() {
            return prtOrd;
        }

        /** 세션 장바구니 키. 원본 registCourse 가 넘기는 복합키 6개와 1:1 대응한다. */
        public String key() {
            return saCd + "/" + SA_OBJ_DIV_RCD + "/" + sbCd + "/" + SB_OBJ_DIV_RCD
                    + "/" + cuCd + "/" + CU_OBJ_DIV_RCD;
        }

        @Override
        public String toString() {
            return "SmCourse{" + key() + " " + sbNm + "}";
        }
    }

    // ================================================================= 행 빌더

    /** 컬럼 전부를 빈 문자열로 채운 행. 패키지 내 {@link CourseCatalog} 도 같이 쓴다. */
    static Map<String, Object> blank(List<NexacroColumn> cols) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (NexacroColumn c : cols) {
            row.put(c.getId(), "");
        }
        return row;
    }

    /** 선언되지 않은 컬럼에 값을 넣으면 즉시 터진다(오타 방어). */
    static void put(Map<String, Object> row, String key, Object value) {
        if (!row.containsKey(key)) {
            throw new IllegalArgumentException("unknown column: " + key);
        }
        row.put(key, value);
    }

    /** ds_result 1행. */
    public static Map<String, Object> result(int code, String msg) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("code", code);
        r.put("msg", msg == null ? "" : msg);
        return r;
    }

    /** ds_netfunnel 1행. */
    public static Map<String, Object> netfunnel(String check) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("check", check);
        return r;
    }

    /** ds_useMacro 1행. */
    public static Map<String, Object> useMacro(String yn) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("useMacro", yn);
        return r;
    }

    /** ds_yearSmtRcd 1행 (수강신청 / 예비수강 / 계절수요조사 공통 4컬럼 스키마). */
    public Map<String, Object> yearSmtRcd(boolean seasonal) {
        Map<String, Object> r = blank(YEAR_SMT_RCD_COLUMNS);
        put(r, "SCH_YEAR_RCD", SCH_YEAR_RCD);
        put(r, "SCH_YEAR_NM", SCH_YEAR_NM);
        put(r, "SMT_RCD", seasonal ? SM_SMT_RCD : SMT_RCD);
        put(r, "SMT_RCD_NM", seasonal ? SM_SMT_RCD_NM : SMT_RCD_NM);
        return r;
    }

    /** ds_yearSmtRcd 1행 (개설과목조회 2종의 14컬럼 스키마). */
    public Map<String, Object> listYearSmtRcd(boolean seasonal) {
        Map<String, Object> r = blank(LIST_YEAR_SMT_COLUMNS);
        put(r, "ORD", 1);
        put(r, "YEAR", SCH_YEAR_RCD);
        put(r, "SCH_YEAR_NM", SCH_YEAR_NM);
        put(r, "SMT", seasonal ? SM_SMT_RCD : SMT_RCD);
        put(r, "SMT_NM", seasonal ? SM_SMT_RCD_NM : SMT_RCD_NM);
        put(r, "BEG_DT", FixtureRepository.CUR_YEAR + "0812");
        put(r, "BEF_DT", FixtureRepository.CUR_YEAR + "0811");
        put(r, "END_DT", FixtureRepository.CUR_YEAR + "0814");
        put(r, "ST_TIME", "0900");
        put(r, "END_TIME", "1700");
        put(r, "SYYYY", FixtureRepository.CUR_YEAR);
        put(r, "SMONTH", "08");
        put(r, "SDD", "12");
        put(r, "SSYSDATE", FixtureRepository.CUR_YEAR + "0812090000");
        return r;
    }

    /** ds_studInfo (수강신청 / 예비수강신청) 1행. */
    public Map<String, Object> studInfo(String studId) {
        Map<String, Object> r = blank(STUD_INFO_COLUMNS);
        put(r, "camDivNm", CAMPUS_DIV_NM);
        put(r, "studDivNm", "학부생");
        put(r, "dayNgtNm", "주간");
        put(r, "ccrGrade", "3");
        put(r, "studNo", studNo(studId));
        put(r, "studId", studId);
        put(r, "maxPnt", String.valueOf(MAX_PNT));
        put(r, "minPnt", String.valueOf(MIN_PNT));
        put(r, "yearSmtRcdNm", SCH_YEAR_NM + " " + SMT_RCD_NM);
        put(r, "etcInfo", "최소 " + MIN_PNT + "학점 ~ 최대 " + MAX_PNT + "학점 신청 가능합니다.");
        return r;
    }

    /** ds_studInfo (개설과목조회 2종) 1행 — 6컬럼. */
    public Map<String, Object> listStudInfo(String studId, boolean seasonal) {
        Map<String, Object> r = blank(LIST_STUD_INFO_COLUMNS);
        put(r, "ccrGrade", "3");
        put(r, "studNo", studNo(studId));
        put(r, "studId", studId);
        put(r, "maxPnt", String.valueOf(seasonal ? 6 : MAX_PNT));
        put(r, "minPnt", String.valueOf(seasonal ? 0 : MIN_PNT));
        put(r, "yearSmtRcdNm", SCH_YEAR_NM + " " + (seasonal ? SM_SMT_RCD_NM : SMT_RCD_NM));
        return r;
    }

    /** ds_studTlsnInfo 1행 — 신청 한도 판정용. */
    public Map<String, Object> studTlsnInfo(String studId) {
        Map<String, Object> r = blank(STUD_TLSN_INFO_COLUMNS);
        put(r, "STUD_ID", studId);
        put(r, "MIN_PNT", MIN_PNT);
        put(r, "MAX_PNT", MAX_PNT);
        put(r, "STUD_DIV_RCD", "CC00501");
        put(r, "STS_CD", "10");
        put(r, "SCH_YEAR_RCD", SCH_YEAR_RCD);
        put(r, "SMT_RCD", SMT_RCD);
        put(r, "GRADE", "3");
        put(r, "DEPT_CD", FixtureRepository.DEMO_DEPT_CD);
        return r;
    }

    /** ds_tlsnStudInfo 1행 — 학적 상세(화면 상단 학생정보 헤더). */
    public Map<String, Object> tlsnStudInfo(String studId) {
        Map<String, Object> r = blank(TLSN_STUD_INFO_COLUMNS);
        fillStudDetail(r, studId);
        return r;
    }

    /** ds_studInfo (계절학기 수요조사) 1행 — 학적 상세 + YEAR_SMT_RCD_NM. */
    public Map<String, Object> smStudInfo(String studId) {
        Map<String, Object> r = blank(SM_STUD_INFO_COLUMNS);
        fillStudDetail(r, studId);
        put(r, "YEAR_SMT_RCD_NM", SCH_YEAR_NM + " " + SM_SMT_RCD_NM);
        return r;
    }

    private void fillStudDetail(Map<String, Object> r, String studId) {
        put(r, "STUD_ID", studId);
        put(r, "STUD_NO", studNo(studId));
        put(r, "REP_NM_KR", FixtureRepository.DEMO_USER_NAME);
        put(r, "SA_CD", FixtureRepository.DEMO_DEPT_CD);
        put(r, "SA_NM", FixtureRepository.DEMO_DEPT_NM);
        put(r, "DEP_NM", FixtureRepository.DEMO_DEPT_NM);
        put(r, "COLG_CD", FixtureRepository.DEMO_COLLEGE_CD);
        put(r, "COLG_NM", FixtureRepository.DEMO_COLLEGE_NM);
        put(r, "GRADE", 3);
        put(r, "NGRADE", 3);
        put(r, "PROC_RSLT_YEAR", 3);
        put(r, "STAT_RCD", "10");
        put(r, "STUD_DIV_RCD", "CC00501");
        put(r, "STUD_DIV_NM", "학부생");
        put(r, "DAY_NIGHT_DIV_RCD", "CA02501");
        put(r, "DAY_NIGHT_DIV_NM", "주간");
        put(r, "CAMPUS_DIV_RCD", CAMPUS_DIV_RCD);
        put(r, "CAMPUS_DIV_NM", CAMPUS_DIV_NM);
        put(r, "CLASS_RCD", "A");
        put(r, "USA_CD", FixtureRepository.DEMO_COLLEGE_CD);
        put(r, "TRK_NM", "소프트웨어트랙");
        // 복수전공 2개 + 제4전공 자리(원본 BindItem 이 DOBL_NM3 를 참조한다), 부전공 1개.
        put(r, "DOBL_CD1", "0402");
        put(r, "DOBL_NM1", "정보보안학과");
        put(r, "DOBL_CD2", "");
        put(r, "DOBL_NM2", "");
        put(r, "DOBL_CD3", "");
        put(r, "DOBL_NM3", "");
        put(r, "MINO_CD", "0601");
        put(r, "MINO_NM", "경영학과");
    }

    /** ds_openDept — 개설학과 콤보. */
    public List<Map<String, Object>> openDept() {
        List<Map<String, Object>> out = new ArrayList<>();
        int n = 0;
        for (Map.Entry<String, String> e : DEPT.entrySet()) {
            n++;
            Map<String, Object> r = blank(OPEN_DEPT_COLUMNS);
            put(r, "rowCheck", "0");
            put(r, "rowListNum", n);
            put(r, "CD", e.getKey());
            put(r, "CD_NM", e.getValue());
            put(r, "CAMPUS_DIV_RCD", CAMPUS_DIV_RCD);
            out.add(r);
        }
        return out;
    }

    /**
     * ds_studInfo (학적정보 조회 공통 서브폼) 1행.
     *
     * <p>화면 바인딩은 라벨과 컬럼이 한 칸씩 어긋난 것처럼 보이지만 원본 그대로다:
     * <pre>
     *   학적 ← strStudNo(학번)   학생 ← strStud(성명)   소속 ← strDept
     *   과정 ← strCourse         기타 ← strRemark
     * </pre>
     * {@code strPhoto} 는 증명사진 파일명이다. 등록분이 없으면 빈 값이고
     * {@code gfn_wsImageView} 가 기본 이미지를 그린다.
     */
    public Map<String, Object> csrStudInfo(String studId) {
        Map<String, Object> r = blank(CSR_STUD_INFO_COLUMNS);
        put(r, "studId", studId);
        put(r, "studNo", studNo(studId));
        put(r, "strStudId", studId);
        put(r, "strStudNo", studNo(studId));
        put(r, "strStud", FixtureRepository.DEMO_USER_NAME);
        put(r, "strDept", FixtureRepository.DEMO_COLLEGE_NM + " " + FixtureRepository.DEMO_DEPT_NM);
        put(r, "strCourse", "학사과정");
        put(r, "strRemark", "");
        put(r, "strPhoto", "");
        return r;
    }

    /** ds_academic — 학년 콤보(1~4학년). */
    public List<Map<String, Object>> academic() {
        List<Map<String, Object>> out = new ArrayList<>(4);
        for (int i = 1; i <= 4; i++) {
            Map<String, Object> r = blank(ACADEMIC_COLUMNS);
            put(r, "rowCheck", "0");
            put(r, "rowListNum", i);
            put(r, "CD", String.valueOf(i));
            put(r, "CD_NM", i + "학년");
            out.add(r);
        }
        return out;
    }

    /**
     * ds_list (예비수강신청 좌측 '학점 이수 내역') — 이수구분별 졸업기준/취득학점.
     * 그리드는 cmpDivRcdNm / cmpVl(졸업기준) / getPnt(취득학점) 3컬럼만 보여준다.
     */
    public List<Map<String, Object>> pntList(String studId) {
        String[][] rows = {
                {"CA00810", "전공필수", "45", "33"},
                {"CA00811", "전공선택", "36", "21"},
                {"CA00820", "교양필수", "18", "16"},
                {"CA00821", "교양선택", "15", "12"},
                {"CA00840", "자유선택", "16", "9"}
        };
        List<Map<String, Object>> out = new ArrayList<>(rows.length);
        int n = 0;
        for (String[] f : rows) {
            n++;
            Map<String, Object> r = blank(PNT_LIST_COLUMNS);
            put(r, "rowCheck", "0");
            put(r, "rowListNum", n);
            put(r, "studId", studId);
            put(r, "studNo", studNo(studId));
            put(r, "studNm", FixtureRepository.DEMO_USER_NAME);
            put(r, "spDivRcd", "CA00101");
            put(r, "kindRcdNm", "주전공");
            put(r, "saCd", FixtureRepository.DEMO_DEPT_CD);
            put(r, "saNm", FixtureRepository.DEMO_DEPT_NM);
            put(r, "aplyYearRcdNm", (Integer.parseInt(FixtureRepository.CUR_YEAR) - 2) + "학년도");
            put(r, "cmpDivRcd", f[0]);
            put(r, "cmpDivRcdNm", f[1]);
            put(r, "cmpVl", Integer.parseInt(f[2]));
            put(r, "getPnt", Integer.parseInt(f[3]));
            out.add(r);
        }
        return out;
    }

    /**
     * ds_tlsnReqList 1행. 수강신청/예비수강신청이 재수강 컬럼 이름만 다르므로
     * {@code reColumnId} 로 구분한다("RE_TLSN_SB_CD_NM" 또는 "RE_NM").
     *
     * @param seq        1부터 시작하는 행 번호
     * @param tlsnRefKey 신청 레코드 키(deleteCourse 의 두 번째 인자)
     * @param applyDthr  신청 일시(yyyyMMddHHmmss)
     * @param reTlsnNm   재수강 과목명. 없으면 빈 문자열
     */
    public Map<String, Object> tlsnReqRow(List<NexacroColumn> columns, String reColumnId,
                                          Course c, String studId, int seq, String tlsnRefKey,
                                          String applyDthr, String reTlsnNm, int tlsnCnt) {
        Map<String, Object> r = blank(columns);
        put(r, "rowCheck", "0");
        put(r, "rowListNum", seq);
        put(r, "STUD_ID", studId);
        put(r, "REF_KEY", c.getRefKey());
        put(r, "TLSN_REF_KEY", tlsnRefKey);
        put(r, "SB_CD", c.getSbCd());
        put(r, "SB_OBJ_DIV_RCD", SB_OBJ_DIV_RCD);
        put(r, "SB_CD_NM", c.getSbNm());
        put(r, "DIVCLS_CD", c.getDivclsCd());
        put(r, "DIVCLS_NM", c.getDivclsCd() + "분반");
        put(r, "DIVCLS_SHORT_NM", c.getDivclsCd());
        put(r, "PNT", c.getPnt());
        put(r, "PROF_NM", c.getProfNm());
        put(r, "CLASSTIME_NM", c.getClasstimeNm());
        put(r, "CLASSROOM_NM", c.getClassroomNm());
        put(r, "CMP_DIV_RCD", c.getCmpDivRcd());
        put(r, "CMP_DIV_RCD_NM", c.getCmpDivRcdNm());
        put(r, "EXP_YN", c.getExpYn());
        put(r, "TLSN_CNT", tlsnCnt);
        put(r, "TLSN_DIV_RCD", "CA02601");
        put(r, "TLSN_DIV_RCD_NM", "정상신청");
        put(r, "TLSNER_DIV_RCD", "CC00501");
        put(r, "TLSNER_DIV_RCD_NM", "학생");
        put(r, "APPLY_DTHR", applyDthr);
        // CANCEL_DTHR 은 취소된 신청에만 값이 있다. 목록에는 유효 신청만 나오므로 빈 값.
        put(r, "CANCEL_DTHR", "");
        put(r, "CANCEL_BUTTON", "취소");
        put(r, "PRT_ORD", String.valueOf(c.getPrtOrd()));
        put(r, reColumnId, reTlsnNm == null ? "" : reTlsnNm);
        return r;
    }

    /**
     * ds_tlsnTimeTable — 신청 과목들을 요일×교시 매트릭스로 편다.
     * LTT 오름차순 1..9 교시를 항상 내려준다(클라이언트에 정렬 로직이 없다).
     */
    public List<Map<String, Object>> timeTable(List<Course> registered) {
        List<Map<String, Object>> out = new ArrayList<>();
        // [교시][요일] 셀 내용
        String[][] cell = new String[LAST_PERIOD + 1][8];
        for (Course c : registered) {
            for (int[] slot : c.getSlots()) {
                int day = slot[0];
                int period = slot[1];
                if (day < 1 || day > 7 || period < FIRST_PERIOD || period > LAST_PERIOD) {
                    continue;
                }
                String text = c.getSbNm() + "\n" + c.getClassroomNm();
                cell[period][day] = (cell[period][day] == null)
                        ? text
                        : cell[period][day] + " / " + text;
            }
        }
        for (int period = FIRST_PERIOD; period <= LAST_PERIOD; period++) {
            Map<String, Object> r = blank(TIME_TABLE_COLUMNS);
            put(r, "rowCheck", "0");
            put(r, "rowListNum", period);
            put(r, "LTT", period);
            // W0 은 그리드 맨 오른쪽 "주" 칸이다. 이 복제본에서는 쓰지 않는다.
            put(r, "W0", "");
            for (int day = 1; day <= 7; day++) {
                put(r, "W" + day, cell[period][day] == null ? "" : cell[period][day]);
            }
            out.add(r);
        }
        return out;
    }

    /** ds_list (계절학기 수요조사 개설목록) 1행. */
    public Map<String, Object> smOpenRow(SmCourse c, int seq) {
        Map<String, Object> r = blank(SM_OPEN_LIST_COLUMNS);
        fillSmCommon(r, c, seq);
        put(r, "NEED_DIVCLS_NUM", c.getNeedDivclsNum());
        put(r, "CNFM_YN", c.getCnfmYn());
        put(r, "REMARK", c.getRemark());
        put(r, "BUTTON", "신청");
        return r;
    }

    /** ds_reqList (계절학기 수요조사 신청내역) 1행. */
    public Map<String, Object> smReqRow(SmCourse c, int seq) {
        Map<String, Object> r = blank(SM_REQ_LIST_COLUMNS);
        fillSmCommon(r, c, seq);
        put(r, "BUTTON", "취소");
        return r;
    }

    private void fillSmCommon(Map<String, Object> r, SmCourse c, int seq) {
        put(r, "rowCheck", "0");
        put(r, "rowListNum", seq);
        put(r, "SCH_YEAR_RCD", SCH_YEAR_RCD);
        put(r, "SCH_YEAR_RCD_NM", SCH_YEAR_NM);
        put(r, "SMT_RCD", SM_SMT_RCD);
        put(r, "SMT_RCD_NM", SM_SMT_RCD_NM);
        put(r, "SA_CD", c.getSaCd());
        put(r, "SA_NM", c.getSaNm());
        put(r, "SA_OBJ_DIV_RCD", SA_OBJ_DIV_RCD);
        put(r, "SB_CD", c.getSbCd());
        put(r, "SB_NM", c.getSbNm());
        put(r, "SB_OBJ_DIV_RCD", SB_OBJ_DIV_RCD);
        put(r, "CU_CD", c.getCuCd());
        put(r, "CU_OBJ_DIV_RCD", CU_OBJ_DIV_RCD);
        put(r, "CMP_DIV_RCD", c.getCmpDivRcd());
        put(r, "CMP_DIV_NM", c.getCmpDivNm());
        put(r, "PNT", c.getPnt());
        put(r, "THEO_TC", c.getTheoTc());
        put(r, "EPAC_TC", c.getEpacTc());
    }

    // ================================================================= 기타

    /** 학번. 로그인 아이디가 곧 학번인 합성 규칙이다. */
    public static String studNo(String studId) {
        return (studId == null || studId.trim().isEmpty())
                ? FixtureRepository.DEMO_STUDENT_NO : studId.trim();
    }
}
