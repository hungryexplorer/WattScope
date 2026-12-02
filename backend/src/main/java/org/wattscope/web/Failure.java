package org.wattscope.web;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;

public class Failure extends RuntimeException {
    public final int status;
    public final String code;
    public final Map<String, Object> extra;
    public Failure(int status, String code, String detail) { this(status, code, detail, Map.of()); }
    public Failure(int status, String code, String detail, Map<String, Object> extra) {
        super(detail);
        this.status = status;
        this.code = code;
        this.extra = extra;
    }
    public static Failure invalid(String code, String detail) { return new Failure(422, code, detail); }
    public static Failure missing() { return new Failure(404,"NOT_FOUND","The requested resource does not exist."); }
    public Map<String, Object> body(String requestId) {
        var result = new LinkedHashMap<String,Object>();
        result.put("type","about:blank");
        result.put("title", HttpStatus.valueOf(status).getReasonPhrase());
        result.put("status",status);
        result.put("code",code);
        result.put("detail",getMessage());
        result.put("requestId",requestId);
        result.putAll(extra);
        return result;
    }
}
