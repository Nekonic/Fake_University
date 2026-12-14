package kr.ac.woosuk.nwas.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import kr.ac.woosuk.nwas.data.FixtureRepository;
import kr.ac.woosuk.nwas.data.MenuRepository;
import kr.ac.woosuk.nwas.data.SugangFixtures;
import kr.ac.woosuk.nwas.data.SugangFixtures.Course;
import kr.ac.woosuk.nwas.nexacro.NexacroColumn;
import kr.ac.woosuk.nwas.nexacro.NexacroDataset;
import kr.ac.woosuk.nwas.nexacro.NexacroXmlReader;

/**
 * {@code nx/doAction.do} 범용 디스패처의 서비스 레지스트리.
 *
 * <p>원본 서버는 {@code nameSpace}(MyBatis 매퍼 네임스페이스) + {@code sqlId} 를 그대로 받아
 * 해당 SQL 을 실행하는 <b>범용 SQL 실행기</b>였다. 우리 복제본에는 DB 가 없으므로
 * "(nameSpace, sqlId) → 핸들러 함수" 매핑만 두고, 등록되지 않은 조합은
 * <b>빈 결과 + ErrorCode 0</b> 으로 답한다.
 *
 * <h3>왜 미등록을 오류로 만들면 안 되는가</h3>
 * {@code ComService.transactionCallback} 은 음수 ErrorCode 를 받으면
 * ({@code sController} 가 {@code portlet/} 을 포함하지 않는 한) {@code gfn_alertMsg} 로
 * 팝업을 띄우고 promise 를 reject 한다. 화면 65종 중 상당수가 폼 로드시
 * 3~5단 체인 조회를 돌리므로, 미구현 SQL 하나가 오류를 내면 그 뒤 체인이 전부 끊기고
 * 사용자에게는 알림 팝업만 쌓인다. 빈 그리드("조회된 자료가 없습니다") 가 훨씬 낫다.
 *
 * <h3>등록/수정/삭제 계열은 전부 스텁이다</h3>
 * {@code save / insert / update / delete / merge / *Single / *All} 은
 * <b>아무것도 영속화하지 않는다</b>. 입력 데이터셋의 행 수만 세어 {@link Result#getAffected()}
 * 로 돌려주고 ErrorCode 0 으로 응답한다. 원본과 달리 DB 가 없으므로
 * 재조회하면 변경 전 픽스처가 그대로 다시 내려온다 — 의도된 동작이다.
 *
 * <h3>action 값 (ComService.$ 실측)</h3>
 * <pre>
 *   select / searchBlob                     조회
 *   save                                    sqlId 가 "insert^update^delete" 로 온다
 *   insert / update / delete / merge        행 단위 처리
 *   insertSingle / updateSingle / …         args 만으로 1회 실행
 *   insertAll / updateAll / deleteAll       inds 플래그 ":A" 로 런타임 생성
 *   execute / call                          outKey 가 있으면 1행 Dataset 으로 OUT 파라미터 반환
 *   uploadBlob                              nx/uploadBlob.do 전용(여기로는 오지 않는다)
 * </pre>
 */
@Service
public class NxServiceRegistry {

    private static final Logger log = LoggerFactory.getLogger(NxServiceRegistry.class);

    // =================================================================== action 상수

    public static final String ACTION_SELECT = "select";
    public static final String ACTION_SEARCH_BLOB = "searchBlob";
    public static final String ACTION_SAVE = "save";
    public static final String ACTION_INSERT = "insert";
    public static final String ACTION_UPDATE = "update";
    public static final String ACTION_DELETE = "delete";
    public static final String ACTION_MERGE = "merge";
    public static final String ACTION_INSERT_SINGLE = "insertSingle";
    public static final String ACTION_UPDATE_SINGLE = "updateSingle";
    public static final String ACTION_DELETE_SINGLE = "deleteSingle";
    public static final String ACTION_MERGE_SINGLE = "mergeSingle";
    public static final String ACTION_INSERT_ALL = "insertAll";
    public static final String ACTION_UPDATE_ALL = "updateAll";
    public static final String ACTION_DELETE_ALL = "deleteAll";
    public static final String ACTION_EXECUTE = "execute";
    public static final String ACTION_CALL = "call";
    public static final String ACTION_UPLOAD_BLOB = "uploadBlob";

    /** {@code register(ns, ANY_SQL_ID, ...)} 로 네임스페이스 전체 기본 핸들러를 등록할 때 쓴다. */
    public static final String ANY_SQL_ID = "*";

    // =================================================================== 요청/응답 모델

    /**
     * {@code <Parameter id="_NEXA_SVC_{n}_">} 하나를 디코드·파싱한 결과.
     *
     * <p>필드 이름은 와이어 JSON 의 키와 1:1 이다
     * ({@code svcId, action, nameSpace, sqlId, inds, outds, args, validSql, outKey,
     * menuSeq, isPrivacy}).
     */
    public static final class Svc {

        private String svcId = "";
        private String action = "";
        private String nameSpace = "";
        private String sqlId = "";
        /** 입력 데이터셋의 <b>와이어 이름</b>. {@code {로컬DS명}_{svcList인덱스}} 형태(예: ds_list_0). */
        private String inds = "";
        /** 응답 Dataset 의 id 로 그대로 써야 하는 이름. 비어 있으면 응답 데이터셋이 없다. */
        private String outds = "";
        /** execute/call 의 OUT 파라미터 이름을 {@code ^} 로 이은 문자열. */
        private String outKey = "";
        private String menuSeq = "";
        private boolean privacy;

        private final Map<String, String> args = new LinkedHashMap<>();
        private final Map<String, String> validSql = new LinkedHashMap<>();

        private List<Map<String, String>> inputRows = Collections.emptyList();
        private List<String> inputRowTypes = Collections.emptyList();

        /** 세션 로그인 아이디. {@code doActionByNotLogin.do} 로 들어오면 null 일 수 있다. */
        private String loginId;

        /** 수강신청 세션 장바구니 스냅샷. 디스패처가 채운다. */
        private List<Enrolled> enrollments = Collections.emptyList();

        public String getSvcId() {
            return svcId;
        }

        public Svc setSvcId(String v) {
            this.svcId = nvl(v);
            return this;
        }

        public String getAction() {
            return action;
        }

        public Svc setAction(String v) {
            this.action = nvl(v);
            return this;
        }

        public String getNameSpace() {
            return nameSpace;
        }

        public Svc setNameSpace(String v) {
            this.nameSpace = nvl(v);
            return this;
        }

        public String getSqlId() {
            return sqlId;
        }

        public Svc setSqlId(String v) {
            this.sqlId = nvl(v);
            return this;
        }

        public String getInds() {
            return inds;
        }

        /** 콜론 플래그({@code :U}/{@code :A})가 붙어 있으면 떼어낸다. */
        public Svc setInds(String v) {
            String s = nvl(v);
            int colon = s.indexOf(':');
            this.inds = (colon < 0) ? s : s.substring(0, colon);
            return this;
        }

        public String getOutds() {
            return outds;
        }

        public Svc setOutds(String v) {
            this.outds = nvl(v);
            return this;
        }

        public String getOutKey() {
            return outKey;
        }

        public Svc setOutKey(String v) {
            this.outKey = nvl(v);
            return this;
        }

        /** {@code outKey} 를 {@code ^} 로 나눈 OUT 파라미터 이름들. 없으면 빈 리스트. */
        public List<String> getOutKeys() {
            if (outKey.isEmpty()) {
                return Collections.emptyList();
            }
            List<String> out = new ArrayList<>();
            for (String k : outKey.split("\\^", -1)) {
                String t = k.trim();
                if (!t.isEmpty()) {
                    out.add(t);
                }
            }
            return out;
        }

        /**
         * {@code save} 액션의 sqlId 3분할. {@code [0]=insert [1]=update [2]=delete}.
         * 빈 문자열은 "해당 타입 미지원" 을 뜻한다.
         *
         * <p>원본은 sqlId 배열이 4개 이상이면 sqlId 를 통째로 빈 문자열로 만든다
         * ({@code if(_r.length<=3)} 안에서만 채운다).
         */
        public String[] getSaveSqlIds() {
            String[] out = {"", "", ""};
            if (sqlId.isEmpty()) {
                return out;
            }
            String[] parts = sqlId.split("\\^", -1);
            for (int i = 0; i < 3 && i < parts.length; i++) {
                out[i] = parts[i];
            }
            return out;
        }

        public String getMenuSeq() {
            return menuSeq;
        }

        public Svc setMenuSeq(String v) {
            this.menuSeq = nvl(v);
            return this;
        }

        public boolean isPrivacy() {
            return privacy;
        }

        public Svc setPrivacy(boolean v) {
            this.privacy = v;
            return this;
        }

        /** 와이어에 실려온 그대로의 args. 값에 따옴표나 {@code %20} 이 남아 있을 수 있다. */
        public Map<String, String> getArgs() {
            return args;
        }

        public Svc putArg(String name, String value) {
            if (name != null) {
                args.put(name, value);
            }
            return this;
        }

        /** args 원문. 없으면 빈 문자열(JSON null 이었으면 null 이 들어 있을 수 있다). */
        public String arg(String name) {
            String v = args.get(name);
            return (v == null) ? "" : v;
        }

        /**
         * 화면 관례를 되돌린 args 값.
         * {@code %20}(공백 치환)과 {@code '…'}/{@code "…"} 감싸기를 모두 푼다.
         */
        public String argValue(String name) {
            return NexacroXmlReader.stripQuote(NexacroXmlReader.decodePercent(arg(name)));
        }

        /** args 값이 비어 있으면 기본값. */
        public String argValue(String name, String fallback) {
            String v = argValue(name);
            return v.isEmpty() ? fallback : v;
        }

        /** {@code validSql} 블록({@code validNameSpace/validSqlId/validValue/validMsg}). */
        public Map<String, String> getValidSql() {
            return validSql;
        }

        public Svc putValidSql(String name, String value) {
            if (name != null) {
                validSql.put(name, value);
            }
            return this;
        }

        /** {@code inds} 가 가리키는 입력 데이터셋의 행들. 없으면 빈 리스트. */
        public List<Map<String, String>> getInputRows() {
            return inputRows;
        }

        public Svc setInputRows(List<Map<String, String>> rows) {
            this.inputRows = (rows == null) ? Collections.emptyList() : rows;
            return this;
        }

        /** {@code <Row type>} 값. {@code insert/update/delete/normal}. getInputRows 와 같은 순서. */
        public List<String> getInputRowTypes() {
            return inputRowTypes;
        }

        public Svc setInputRowTypes(List<String> types) {
            this.inputRowTypes = (types == null) ? Collections.emptyList() : types;
            return this;
        }

        public String getLoginId() {
            return loginId;
        }

        public Svc setLoginId(String v) {
            this.loginId = v;
            return this;
        }

        /**
         * 수강신청 화면({@code hak/ccr/extCcrCTlsnReqForStud})의 세션 장바구니 스냅샷.
         *
         * <p>레지스트리에는 요청/세션이 없으므로 디스패처가 넣어 준다. 비어 있으면
         * {@link NxServiceRegistry#seedEnrollments()}(= 장바구니가 아직 없을 때
         * 수강신청 화면이 심는 것과 같은 시드) 를 대신 쓴다.
         */
        public List<Enrolled> getEnrollments() {
            return enrollments;
        }

        public Svc setEnrollments(List<Enrolled> v) {
            this.enrollments = (v == null) ? Collections.emptyList() : v;
            return this;
        }

        public boolean isAuthenticated() {
            return loginId != null && !loginId.isEmpty();
        }

        /** 레지스트리 조회 키. */
        public String key() {
            return nameSpace + "." + sqlId;
        }

        @Override
        public String toString() {
            return "[" + action + "] " + nameSpace + "." + sqlId
                    + (outds.isEmpty() ? "" : " -> " + outds);
        }

        private static String nvl(String v) {
            return (v == null) ? "" : v;
        }
    }

    /**
     * 수강신청 1건의 스냅샷. 수강신청 화면의 세션 장바구니와 수강신청조회 화면이
     * <b>같은 과목 세트</b>를 보게 하는 최소 전달 단위다.
     *
     * <p>{@code refKey} 는 {@link SugangFixtures} 네임스페이스({@code OPN{연도}2{일련}}) 다.
     * 예전에는 이 화면만 {@code R{sbCd}{divclsCd}} 를 따로 만들어 써서, 같은 학생인데
     * 두 화면의 과목이 서로 달랐다.
     */
    public static final class Enrolled {

        private final String tlsnRefKey;
        private final String refKey;
        private final String reTlsnNm;

        public Enrolled(String tlsnRefKey, String refKey, String reTlsnNm) {
            this.tlsnRefKey = (tlsnRefKey == null) ? "" : tlsnRefKey;
            this.refKey = (refKey == null) ? "" : refKey;
            this.reTlsnNm = (reTlsnNm == null) ? "" : reTlsnNm;
        }

        /** 신청 건 식별자({@code TLSN{연도}{6자리}}). 수강취소가 이 값을 되돌려 보낸다. */
        public String getTlsnRefKey() {
            return tlsnRefKey;
        }

        /** 개설강좌 식별자. {@link SugangFixtures#findByRefKey(String)} 의 키다. */
        public String getRefKey() {
            return refKey;
        }

        /** 재수강이면 원 수강 과목 표기, 아니면 빈 문자열. */
        public String getReTlsnNm() {
            return reTlsnNm;
        }
    }

    /** 핸들러 1건의 처리 결과. */
    public static final class Result {

        private final List<NexacroDataset> datasets = new ArrayList<>();
        private int affected;
        private int errorCode;
        private String errorMsg = "";

        private Result() {
        }

        /** 데이터셋 없음, 처리 건수 0. */
        public static Result empty() {
            return new Result();
        }

        public static Result of(NexacroDataset... ds) {
            Result r = new Result();
            for (NexacroDataset d : ds) {
                r.add(d);
            }
            return r;
        }

        /** 등록/수정/삭제 스텁의 처리 건수만 돌려줄 때. */
        public static Result affected(int rows) {
            Result r = new Result();
            r.affected = rows;
            return r;
        }

        /**
         * 업무 오류. code 는 음수여야 클라이언트가 오류로 인식한다.
         *
         * <p>주의: {@code -9998}/{@code -9404}/{@code -9xxxx} 는 operEnv=production 에서
         * 메시지가 고정 문구로 치환되어 msg 가 사라진다. 사용자에게 문구를 보여야 하면
         * {@code -1} 을 써라. {@code -9999} 는 세션 만료 전용이므로 핸들러가 쓰면 안 된다.
         */
        public static Result error(int code, String message) {
            Result r = new Result();
            r.errorCode = code;
            r.errorMsg = (message == null) ? "" : message;
            return r;
        }

        public Result add(NexacroDataset ds) {
            if (ds != null) {
                datasets.add(ds);
            }
            return this;
        }

        public Result withAffected(int rows) {
            this.affected = rows;
            return this;
        }

        public List<NexacroDataset> getDatasets() {
            return Collections.unmodifiableList(datasets);
        }

        public int getAffected() {
            return affected;
        }

        public int getErrorCode() {
            return errorCode;
        }

        public String getErrorMsg() {
            return errorMsg;
        }

        public boolean isError() {
            return errorCode < 0;
        }
    }

    /** (nameSpace, sqlId) 하나에 대응하는 처리 함수. */
    @FunctionalInterface
    public interface Handler {
        Result handle(Svc svc);
    }

    // =================================================================== 상태

    private final Map<String, Handler> handlers = new LinkedHashMap<>();

    private final FixtureRepository fixtures;
    private final MenuRepository menus;
    /** 개설강좌 원천. 수강신청 화면(SugangController)과 <b>같은</b> 데이터를 본다. */
    private final SugangFixtures sugang;

    public NxServiceRegistry(FixtureRepository fixtures, MenuRepository menus,
                             SugangFixtures sugang) {
        this.fixtures = fixtures;
        this.menus = menus;
        this.sugang = sugang;
        registerKnownServices();
    }

    // =================================================================== 등록 / 조회

    /**
     * 핸들러 등록. {@code sqlId} 에 {@link #ANY_SQL_ID} 를 주면 그 네임스페이스의 기본 핸들러가 된다.
     */
    public NxServiceRegistry register(String nameSpace, String sqlId, Handler handler) {
        if (nameSpace == null || sqlId == null || handler == null) {
            throw new IllegalArgumentException("nameSpace/sqlId/handler must not be null");
        }
        handlers.put(nameSpace + "." + sqlId, handler);
        return this;
    }

    /** 등록된 (nameSpace, sqlId) 조합인가. */
    public boolean isRegistered(String nameSpace, String sqlId) {
        return lookup(nvl(nameSpace), nvl(sqlId)) != null;
    }

    /** 등록된 키 목록(진단용). */
    public List<String> registeredKeys() {
        return new ArrayList<>(handlers.keySet());
    }

    /**
     * 서비스 1건 처리.
     *
     * <p>등록되지 않았거나 핸들러가 예외를 던지면 {@link #fallback(Svc)} 로 떨어져
     * <b>빈 결과 + ErrorCode 0</b> 이 된다.
     */
    public Result dispatch(Svc svc) {
        if (svc == null) {
            return Result.empty();
        }

        // CTF: nameSpace/sqlId 가 클라이언트에서 그대로 오는 구조 — 원본 설계 그대로.
        // 원본 서버는 이 두 값을 MyBatis 매퍼 id 로 그대로 이어붙여 임의의 SQL 을 실행했다.
        // 여기서는 화이트리스트(handlers 맵)에 등록된 것만 실제 데이터를 만들고,
        // 나머지는 빈 결과로 흘려보낸다 — 원본 구조는 기록하되 실행 경로를 새로 만들지 않는다.
        Handler handler = lookup(svc.getNameSpace(), svc.getSqlId());
        if (handler == null) {
            log.debug("미등록 서비스 → 빈 결과: {}", svc);
            return fallback(svc);
        }

        try {
            Result r = handler.handle(svc);
            return (r == null) ? fallback(svc) : r;
        } catch (RuntimeException e) {
            // 핸들러 버그로 화면 전체가 알림 팝업에 잠기는 것보다 빈 그리드가 낫다.
            log.warn("핸들러 처리 실패 {} : {}", svc, e.toString());
            return fallback(svc);
        }
    }

    private Handler lookup(String nameSpace, String sqlId) {
        Handler h = handlers.get(nameSpace + "." + sqlId);
        if (h != null) {
            return h;
        }
        return handlers.get(nameSpace + "." + ANY_SQL_ID);
    }

    // =================================================================== 기본 동작

    /**
     * 미등록 서비스의 기본 응답. <b>언제나 ErrorCode 0</b> 이다.
     *
     * <ul>
     *   <li>{@code execute}/{@code call} + {@code outKey} → outKey 이름을 컬럼으로 하는 <b>1행</b> Dataset.
     *       값은 args 에 같은 이름이 있으면 그 값(원본은 OUT 파라미터를 args 로 초기화해 보낸다),
     *       없으면 빈 문자열. 화면들이 {@code isNvl(outYn,"N")} / {@code gfn_isNull(returnTxt)} 로
     *       읽으므로 빈 값이 "아무 일도 없었음" 에 해당한다.</li>
     *   <li>등록/수정/삭제 계열 → <b>영속화하지 않고</b> 처리 건수만 센다. outds 가 있으면 빈 Dataset 도 함께.</li>
     *   <li>그 외(select 등) → outds 이름의 빈 Dataset 1개.</li>
     * </ul>
     *
     * <p>outds 가 비어 있으면 Dataset 을 만들지 않는다(이름을 붙일 수 없다).
     * 응답에 없는 outds 는 클라이언트가 로컬 데이터셋을 건드리지 않으므로,
     * 화면이 호출 전에 {@code clearData()} 를 했다면 그대로 빈 상태로 남는다.
     */
    public Result fallback(Svc svc) {
        String action = svc.getAction();

        if (isProcedure(action) && !svc.getOutKeys().isEmpty()) {
            return Result.of(outKeyDataset(svc));
        }

        if (isMutation(action)) {
            // 스텁: 아무것도 저장하지 않는다. 재조회하면 픽스처가 그대로 다시 내려온다.
            int rows = mutationRowCount(svc);
            log.debug("등록/수정/삭제 스텁(영속화 없음): {} rows={}", svc, rows);
            Result r = Result.affected(rows);
            if (!svc.getOutds().isEmpty()) {
                r.add(emptyDataset(svc.getOutds()));
            }
            return r;
        }

        if (svc.getOutds().isEmpty()) {
            return Result.empty();
        }
        return Result.of(emptyDataset(svc.getOutds()));
    }

    /**
     * 처리 건수. 입력 데이터셋이 있으면 그 행 수, {@code *Single} 처럼 args 만으로 도는
     * 액션이면 1 로 본다(원본이 SQL 을 1회 실행하는 형태).
     */
    private static int mutationRowCount(Svc svc) {
        int rows = svc.getInputRows().size();
        if (rows > 0) {
            return rows;
        }
        return isSingle(svc.getAction()) ? 1 : 0;
    }

    public static boolean isMutation(String action) {
        if (action == null) {
            return false;
        }
        switch (action) {
            case ACTION_SAVE:
            case ACTION_INSERT:
            case ACTION_UPDATE:
            case ACTION_DELETE:
            case ACTION_MERGE:
            case ACTION_INSERT_SINGLE:
            case ACTION_UPDATE_SINGLE:
            case ACTION_DELETE_SINGLE:
            case ACTION_MERGE_SINGLE:
            case ACTION_INSERT_ALL:
            case ACTION_UPDATE_ALL:
            case ACTION_DELETE_ALL:
                return true;
            default:
                return false;
        }
    }

    public static boolean isSingle(String action) {
        return ACTION_INSERT_SINGLE.equals(action)
                || ACTION_UPDATE_SINGLE.equals(action)
                || ACTION_DELETE_SINGLE.equals(action)
                || ACTION_MERGE_SINGLE.equals(action);
    }

    public static boolean isProcedure(String action) {
        return ACTION_EXECUTE.equals(action) || ACTION_CALL.equals(action);
    }

    /** 컬럼 0개 · 행 0개짜리 데이터셋. 클라이언트에서는 "조회 결과 없음" 이 된다. */
    public static NexacroDataset emptyDataset(String id) {
        return new NexacroDataset(id, Collections.<NexacroColumn>emptyList());
    }

    /** outKey 컬럼만 가진 1행 데이터셋. */
    private static NexacroDataset outKeyDataset(Svc svc) {
        List<String> keys = svc.getOutKeys();
        List<NexacroColumn> cols = new ArrayList<>(keys.size());
        Map<String, Object> row = new LinkedHashMap<>();
        for (String k : keys) {
            cols.add(new NexacroColumn(k, "STRING", 256));
            // 원본은 OUT 파라미터를 args 로 함께 보낸다(예: returnNum=0, returnTxt=).
            row.put(k, svc.argValue(k));
        }
        return new NexacroDataset(svc.getOutds().isEmpty() ? "ds_result" : svc.getOutds(), cols)
                .addRow(row);
    }

    // =================================================================== 알려진 조회

    /**
     * 원본 근거가 확인된 조회만 등록한다.
     * 컬럼 이름/타입은 전부 {@code temp/site} 의 화면 정의({@code _setContents} ColumnInfo)에서 뽑았다.
     */
    private void registerKnownServices() {
        // 공통 학기 콤보. 9개 화면이 쓴다(codecolumn=CD, datacolumn=CD_NM).
        register("StdCmn0001", "getSmtGrpList", this::smtGrpList);

        // 수강신청조회 (hak/ccr/stdCcrSTlsnReqList.xfdl)
        register("stdCcrSTlsnReqList", "selectDate", this::tlsnReqDate);
        register("stdCcrSTlsnReqList", "selectStudInfo", this::tlsnReqStudInfo);
        register("stdCcrSTlsnReqList", "selectList", this::tlsnReqList);
        // selectList2 는 selectList 가 0건일 때만 호출되는 예비 경로다. 같은 결과를 준다.
        register("stdCcrSTlsnReqList", "selectList2", this::tlsnReqList);

        // 학생시간표 (hak/ccr/extCcrCScheduleForStud.xfdl) — 0건이면 화면이 알림을 띄우므로 1행 필수.
        register("extCcrCScheduleForStud", "select", this::scheduleForStud);
    }

    // --- StdCmn0001.getSmtGrpList ------------------------------------------------

    /**
     * 학기 그룹 콤보. args {@code strLanGbn}, {@code strSmtGrpRcd}(예 CCR).
     *
     * <p>코드 체계는 {@code gfn_getDefaultYearSmtInfo} 가 쓰는 값과 맞춰야 콤보의
     * {@code set_value(smtRcd)} 가 실제로 선택된다 — 1학기 {@code CA00390} / 2학기 {@code CA00392}.
     */
    private Result smtGrpList(Svc svc) {
        List<NexacroColumn> cols = columns("CD|STRING|32", "CD_NM|STRING|64");
        NexacroDataset ds = new NexacroDataset(outdsOr(svc, "ds_list"), cols);
        ds.addRow(row("CD", "CA00390", "CD_NM", "1학기"));
        ds.addRow(row("CD", "CA00392", "CD_NM", "2학기"));
        return Result.of(ds);
    }

    // --- stdCcrSTlsnReqList ------------------------------------------------------

    /**
     * 수강신청 기간 조회. 화면 ColumnInfo 12컬럼 + 인쇄 버튼이 읽는
     * {@code schYearRcdNm} / {@code smtRcdNm} 2컬럼을 더 싣는다.
     *
     * <p>{@code // CTF: 원본 동작 그대로} — 화면의 {@code btn_printReqList_onclick} 이
     * ColumnInfo 에 선언되지도 않은 두 컬럼을 읽는 것은 원본 결함이다. 결함 자체는 고치지 않고
     * 서버가 값을 실어주는 것으로 원본 서버와 같은 결과를 만든다.
     */
    private Result tlsnReqDate(Svc svc) {
        Map<String, Object> year = currentYearRow();

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("rowCheck", "0");
        r.put("rowListNum", 1);
        r.put("schYearRcd", svc.argValue("schYearRcd", FixtureRepository.CUR_YEAR));
        r.put("smtRcd", svc.argValue("smtRcd", FixtureRepository.CUR_SMT_RCD));
        r.put("stDt", str(year.get("stDt")));
        r.put("endDt", str(year.get("endDt")));
        r.put("stTime", str(year.get("stTime")));
        r.put("endTime", str(year.get("endTime")));
        r.put("stDthr", str(year.get("stDthr")));
        r.put("endDthr", str(year.get("endDthr")));
        r.put("begDt", str(year.get("keyBegDt")));
        r.put("befDt", str(year.get("keyBefDt")));
        r.put("schYearRcdNm", str(year.get("yearNm")));
        r.put("smtRcdNm", str(year.get("smtNm")));

        NexacroDataset ds = new NexacroDataset(outdsOr(svc, "ds_date"), columns(
                "rowCheck|STRING|32", "rowListNum|BIGDECIMAL|8",
                "schYearRcd|STRING|32", "smtRcd|STRING|32",
                "stDt|STRING|32", "endDt|STRING|32",
                "stTime|STRING|32", "endTime|STRING|32",
                "stDthr|STRING|32", "endDthr|STRING|32",
                "begDt|STRING|32", "befDt|STRING|32",
                "schYearRcdNm|STRING|32", "smtRcdNm|STRING|32")).addRow(r);
        return Result.of(ds);
    }

    /**
     * 수강신청조회 학생 정보. 화면의 {@code ds_studInfo} 는 ColumnInfo 가 비어 있어
     * <b>서버 응답이 컬럼을 결정</b>한다. 화면 코드가 읽는 것은 {@code saNm}, {@code procRsltYear} 둘뿐이다.
     */
    private Result tlsnReqStudInfo(Svc svc) {
        Map<String, Object> user = fixtures.userInfo(svc.getLoginId());

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("rowCheck", "0");
        r.put("rowListNum", 1);
        r.put("studId", str(user.get("objId")));
        r.put("studNo", str(user.get("empno")));
        r.put("studNm", str(user.get("userNm")));
        r.put("saCd", FixtureRepository.DEMO_DEPT_CD);
        r.put("saNm", FixtureRepository.DEMO_DEPT_NM);
        r.put("colgCd", FixtureRepository.DEMO_COLLEGE_CD);
        r.put("colgNm", FixtureRepository.DEMO_COLLEGE_NM);
        r.put("procRsltYear", str(user.get("gradeSe")));
        r.put("gradeSeNm", str(user.get("gradeSeNm")));

        NexacroDataset ds = new NexacroDataset(outdsOr(svc, "ds_studInfo"), columns(
                "rowCheck|STRING|32", "rowListNum|BIGDECIMAL|8",
                "studId|STRING|32", "studNo|STRING|32", "studNm|STRING|32",
                "saCd|STRING|32", "saNm|STRING|64",
                "colgCd|STRING|32", "colgNm|STRING|64",
                "procRsltYear|BIGDECIMAL|16", "gradeSeNm|STRING|32")).addRow(r);
        return Result.of(ds);
    }

    /**
     * 수강신청 내역. 화면 {@code ds_list} 29컬럼 그대로.
     *
     * <p>값은 {@link SugangFixtures} 의 개설강좌 표에서 끌어온다 — 수강신청 화면
     * ({@code extCcrCTlsnReqForStud}) 과 <b>같은 원천</b>이다. 따라서 {@code refKey} 도
     * 같은 네임스페이스({@code OPN{연도}2{일련}}) 이고, 두 화면이 같은 과목을 보여준다.
     *
     * <p>세션 장바구니가 있으면 그대로(신청/취소가 즉시 반영), 없으면 수강신청 화면이
     * 처음 열릴 때 심는 것과 같은 시드를 쓴다.
     */
    private Result tlsnReqList(Svc svc) {
        Map<String, Object> user = fixtures.userInfo(svc.getLoginId());
        String studId = str(user.get("objId"));
        String studNo = str(user.get("empno"));
        String studNm = str(user.get("userNm"));
        String grade = str(user.get("gradeSe"));

        NexacroDataset ds = new NexacroDataset(outdsOr(svc, "ds_list"), columns(
                "rowCheck|STRING|32", "rowListNum|BIGDECIMAL|8",
                "sbCd|STRING|32", "procRsltYear|BIGDECIMAL|16", "divclsCd|STRING|32",
                "sbNm|STRING|64", "saCd|STRING|32", "saNm|STRING|64", "divclsNm|STRING|32",
                "studId|STRING|32", "studNo|STRING|32", "studNm|STRING|32",
                "cmpDivRcdNm|STRING|32",
                "reTlsnSchYearRcdNm|STRING|32", "reTlsnSmtRcdNm|STRING|32",
                "reTlsnSbNm|STRING|64", "reTlsnDivRcdNm|STRING|32",
                "gButton|STRING|32", "cmpDivRcd|STRING|32", "pnt|BIGDECIMAL|16",
                "reTlsnSchYearRcd|STRING|32", "reTlsnSmtRcd|STRING|32", "reTlsnDivRcd|STRING|32",
                "tlsnRefKey|STRING|32", "refKey|STRING|32", "expYn|STRING|32",
                "lectTimeCnt|STRING|64", "mainProf|STRING|32", "rdType|STRING|32"));

        List<Enrolled> enrollments = svc.getEnrollments();
        if (enrollments.isEmpty()) {
            enrollments = seedEnrollments();
        }

        int seq = 0;
        for (Enrolled e : enrollments) {
            Course c = sugang.findByRefKey(e.getRefKey());
            if (c == null) {
                // 장바구니에만 남은 유령 키. 수강신청 화면도 같은 방식으로 조용히 건너뛴다.
                continue;
            }
            seq++;

            Map<String, Object> r = new LinkedHashMap<>();
            r.put("rowCheck", "0");
            r.put("rowListNum", seq);
            r.put("sbCd", c.getSbCd());
            r.put("procRsltYear", grade);
            r.put("divclsCd", c.getDivclsCd());
            r.put("sbNm", c.getSbNm());
            r.put("saCd", c.getSaCd());
            r.put("saNm", c.getSaNm());
            r.put("divclsNm", c.getDivclsCd() + "분반");
            r.put("studId", studId);
            r.put("studNo", studNo);
            r.put("studNm", studNm);
            r.put("cmpDivRcd", c.getCmpDivRcd());
            r.put("cmpDivRcdNm", c.getCmpDivRcdNm());
            // 재수강이 아니면 재수강 컬럼은 NULL 로 둔다(값을 넣지 않으면 <Col> 자체가 생략된다).
            if (!e.getReTlsnNm().isEmpty()) {
                r.put("reTlsnSbNm", e.getReTlsnNm());
            }
            r.put("gButton", "강의계획서");
            r.put("pnt", c.getPnt());
            r.put("tlsnRefKey", e.getTlsnRefKey());
            r.put("refKey", c.getRefKey());
            r.put("expYn", c.getExpYn());
            r.put("lectTimeCnt", c.getClasstimeNm());
            r.put("mainProf", c.getProfNm());
            r.put("rdType", "NEW");
            ds.addRow(r);
        }
        return Result.of(ds);
    }

    /**
     * 세션 장바구니가 아직 없을 때 쓰는 초기 신청내역.
     *
     * <p>{@code SugangController.seed} 와 <b>같은 규칙</b>이다: {@link SugangFixtures#seedRegular()}
     * 순서대로 {@code TLSN{연도}{6자리}} 를 1부터 매기고 {@link SugangFixtures#seedReTlsn()} 로
     * 재수강 표기를 붙인다. 두 화면 중 어느 쪽을 먼저 열어도 같은 목록이 나와야 한다.
     */
    private List<Enrolled> seedEnrollments() {
        Map<String, String> reNames = sugang.seedReTlsn();
        List<Course> seed = sugang.seedRegular();
        List<Enrolled> out = new ArrayList<>(seed.size());
        int n = 0;
        for (Course c : seed) {
            n++;
            out.add(new Enrolled(
                    String.format(Locale.ROOT, "TLSN%s%06d", FixtureRepository.CUR_YEAR, n),
                    c.getRefKey(),
                    reNames.get(c.getRefKey())));
        }
        return out;
    }

    // --- extCcrCScheduleForStud --------------------------------------------------

    /**
     * 학생시간표 조회. 화면 {@code ds_result} 20컬럼.
     * {@code rowcount==0} 이면 화면이 "조회된 학생이 존재하지 않습니다." 를 띄우므로 반드시 1행이다.
     */
    private Result scheduleForStud(Svc svc) {
        Map<String, Object> user = fixtures.userInfo(svc.getLoginId());
        Map<String, Object> year = currentYearRow();

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("rowCheck", "0");
        r.put("rowListNum", 1);
        r.put("studId", svc.argValue("studId", str(user.get("objId"))));
        r.put("studNo", svc.argValue("studNo", str(user.get("empno"))));
        r.put("repNm", str(user.get("userNm")));
        r.put("saCd", FixtureRepository.DEMO_DEPT_CD);
        r.put("saNm", FixtureRepository.DEMO_DEPT_NM);
        r.put("procRslt", str(user.get("gradeSe")));
        r.put("schYearRcd", svc.argValue("schYearRcd", FixtureRepository.CUR_YEAR));
        r.put("smtRcd", svc.argValue("smtRcd", FixtureRepository.CUR_SMT_RCD));
        r.put("schYearNm", str(year.get("yearNm")));
        r.put("smtNm", str(year.get("smtNm")));
        r.put("stDt", str(year.get("stDt")));
        r.put("endDt", str(year.get("endDt")));
        r.put("stTime", str(year.get("stTime")));
        r.put("endTime", str(year.get("endTime")));
        r.put("stDthr", str(year.get("stDthr")));
        r.put("endDthr", str(year.get("endDthr")));
        r.put("begDt", str(year.get("keyBegDt")));
        r.put("befDt", str(year.get("keyBefDt")));

        NexacroDataset ds = new NexacroDataset(outdsOr(svc, "ds_result"), columns(
                "rowCheck|STRING|32", "rowListNum|BIGDECIMAL|8",
                "studId|STRING|32", "studNo|STRING|32", "repNm|STRING|32",
                "saCd|STRING|32", "saNm|STRING|64", "procRslt|BIGDECIMAL|16",
                "schYearRcd|STRING|32", "smtRcd|STRING|32",
                "schYearNm|STRING|32", "smtNm|STRING|32",
                "stDt|STRING|32", "endDt|STRING|32", "stTime|STRING|32", "endTime|STRING|32",
                "stDthr|STRING|32", "endDthr|STRING|32",
                "begDt|STRING|32", "befDt|STRING|32")).addRow(r);
        return Result.of(ds);
    }

    // =================================================================== 내부 헬퍼

    /** 응답 Dataset id. 요청의 outds 를 그대로 쓰되, 비어 있으면 화면 기본 이름으로 대체한다. */
    private static String outdsOr(Svc svc, String fallbackId) {
        return svc.getOutds().isEmpty() ? fallbackId : svc.getOutds();
    }

    /** {@code gds_year} 픽스처에서 현재 학기 행(isPeriod=Y). 없으면 마지막 행. */
    private Map<String, Object> currentYearRow() {
        List<Map<String, Object>> rows = fixtures.years();
        Map<String, Object> last = Collections.emptyMap();
        for (Map<String, Object> r : rows) {
            last = r;
            if ("Y".equals(str(r.get("isPeriod")))) {
                return r;
            }
        }
        return last;
    }

    /** {@code "id|TYPE|size"} 표기를 컬럼 목록으로. TYPE/size 는 생략 가능(STRING/기본크기). */
    private static List<NexacroColumn> columns(String... specs) {
        List<NexacroColumn> out = new ArrayList<>(specs.length);
        for (String spec : specs) {
            String[] p = spec.split("\\|", 3);
            String id = p[0];
            String type = (p.length > 1 && !p[1].isEmpty()) ? p[1] : "STRING";
            int size = 0;
            if (p.length > 2) {
                try {
                    size = Integer.parseInt(p[2].trim());
                } catch (NumberFormatException ignore) {
                    size = 0;
                }
            }
            out.add(new NexacroColumn(id, type, size));
        }
        return out;
    }

    /** {@code row("a", 1, "b", 2)} → LinkedHashMap. */
    private static Map<String, Object> row(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            m.put(String.valueOf(kv[i]), kv[i + 1]);
        }
        return m;
    }

    private static String str(Object v) {
        return (v == null) ? "" : String.valueOf(v);
    }

    private static String nvl(String v) {
        return (v == null) ? "" : v;
    }

    /** 메뉴 저장소. 향후 메뉴 기반 조회 핸들러가 쓴다. */
    protected MenuRepository menus() {
        return menus;
    }

    /** 픽스처 저장소. 핸들러 확장 지점. */
    protected FixtureRepository fixtures() {
        return fixtures;
    }
}
