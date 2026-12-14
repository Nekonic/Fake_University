package kr.ac.woosuk.nwas.nexacro;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Nexacro 트랜잭션 응답 1건. {@link NexacroXmlWriter} 가 이것을 Dataset XML 로 직렬화한다.
 *
 * <h3>ErrorCode 규약 (원본 ComService.js / Framework.js 실측)</h3>
 * <ul>
 *   <li>{@code >= 0} : 성공. outds 데이터셋이 클라이언트로 로드된다. 관례상 0, ErrorMsg "SUCCESS".</li>
 *   <li>{@code < 0}  : 실패. {@code datasetloadtype="onsuccess"} 가 기본이므로
 *       클라이언트는 <b>데이터셋을 아예 로드하지 않는다</b> — 실패 응답에 Dataset 을 실어봐야 무시된다.</li>
 *   <li>{@code -9999}: 세션 만료 전용. 클라이언트가 alert 후 {@code main/logout.do} 를 호출하고
 *       {@code location.href="/logout.do"} 로 이동한다.</li>
 *   <li>{@code -9998}: 일반 오류. operEnv=production 이면 메시지가 마스킹된다.</li>
 *   <li>{@code -9404}: 요청 없음.</li>
 *   <li>{@code -90001 ~ -99999}: DB 오류 대역.</li>
 *   <li>{@code -1}   : 프로토콜 오류. 원본 서버가 입력 데이터셋 누락 시 쓰는 값
 *       (예: {@code Required DataSet parameter 'ds_cond' is not present}).</li>
 * </ul>
 *
 * <p>주의: 클라이언트는 ErrorCode 를 {@code parseInt(text)|0} 으로 읽는다.
 * 값이 비어 있거나 숫자가 아니면 <b>조용히 0(성공)</b> 으로 떨어진다.
 * 따라서 오류 응답에서 ErrorCode 를 빠뜨리면 실패가 성공으로 둔갑한다.
 */
public class NexacroResponse {

    /** 성공 시 원본이 쓰는 기본 ErrorMsg. */
    public static final String DEFAULT_SUCCESS_MSG = "SUCCESS";

    /** 세션 만료. 클라이언트가 강제 로그아웃한다. */
    public static final int ERROR_SESSION_EXPIRED = -9999;
    /** 일반 오류. */
    public static final int ERROR_GENERAL = -9998;
    /** 요청 없음. */
    public static final int ERROR_NOT_FOUND = -9404;
    /** 프로토콜/입력 오류. */
    public static final int ERROR_PROTOCOL = -1;

    private int errorCode;
    private String errorMsg;
    private final List<NexacroDataset> datasets = new ArrayList<>();
    /** 사용자 파라미터. key = id, value = [type, value]. 입력 순서 보존. */
    private final Map<String, String[]> params = new LinkedHashMap<>();

    private NexacroResponse(int errorCode, String errorMsg) {
        this.errorCode = errorCode;
        this.errorMsg = errorMsg;
    }

    /** ErrorCode=0, ErrorMsg="SUCCESS". */
    public static NexacroResponse ok() {
        return new NexacroResponse(0, DEFAULT_SUCCESS_MSG);
    }

    /** 실패 응답. code 는 음수여야 클라이언트가 오류로 인식한다. */
    public static NexacroResponse error(int code, String message) {
        return new NexacroResponse(code, message == null ? "" : message);
    }

    /** 세션 만료(-9999). 클라이언트가 main/logout.do 후 /logout.do 로 이동한다. */
    public static NexacroResponse sessionExpired(String message) {
        return error(ERROR_SESSION_EXPIRED,
                message == null ? "세션이 만료되었습니다. 다시 로그인해 주세요." : message);
    }

    /** 입력 데이터셋 누락 — 원본 서버의 문구를 그대로 쓴다. */
    public static NexacroResponse missingDataset(String datasetId) {
        return error(ERROR_PROTOCOL,
                "Required DataSet parameter '" + datasetId + "' is not present");
    }

    /** 데이터셋 추가. */
    public NexacroResponse add(NexacroDataset ds) {
        if (ds != null) {
            datasets.add(ds);
        }
        return this;
    }

    /**
     * 사용자 파라미터 추가. {@code <Parameter id="..." type="...">값</Parameter>} 로 나간다.
     *
     * <p>ErrorCode / ErrorMsg 는 여기로 넣지 마라 — 전용 필드로 항상 먼저 출력되며,
     * 같은 id 를 넣으면 무시된다.
     *
     * @param type null 이면 "string".
     */
    public NexacroResponse param(String id, String type, String value) {
        if (id == null || id.trim().isEmpty()) {
            throw new IllegalArgumentException("Parameter id must not be blank");
        }
        String key = id.trim();
        if ("ErrorCode".equals(key) || "ErrorMsg".equals(key)) {
            return this; // 전용 필드가 이미 출력한다.
        }
        params.put(key, new String[]{
                (type == null || type.trim().isEmpty()) ? "string" : type.trim(),
                value
        });
        return this;
    }

    /** type="string" 으로 파라미터 추가. */
    public NexacroResponse param(String id, String value) {
        return param(id, "string", value);
    }

    public int getErrorCode() {
        return errorCode;
    }

    public String getErrorMsg() {
        return errorMsg;
    }

    public NexacroResponse setErrorCode(int errorCode) {
        this.errorCode = errorCode;
        return this;
    }

    public NexacroResponse setErrorMsg(String errorMsg) {
        this.errorMsg = errorMsg;
        return this;
    }

    public List<NexacroDataset> getDatasets() {
        return Collections.unmodifiableList(datasets);
    }

    /** id, [type, value] 형태의 사용자 파라미터. 입력 순서 보존. */
    public Map<String, String[]> getParams() {
        return Collections.unmodifiableMap(params);
    }

    public boolean isSuccess() {
        return errorCode >= 0;
    }

    @Override
    public String toString() {
        return "NexacroResponse{code=" + errorCode + ", msg=" + errorMsg
                + ", datasets=" + datasets.size() + "}";
    }
}
