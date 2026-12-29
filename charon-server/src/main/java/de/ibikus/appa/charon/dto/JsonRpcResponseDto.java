package de.ibikus.appa.charon.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class JsonRpcResponseDto {
    private String jsonrpc = "2.0";
    private Object id;
    private Object result;
    private JsonRpcErrorDto error;

    public static JsonRpcResponseDto ok(Object id, Object result) {
        JsonRpcResponseDto r = new JsonRpcResponseDto();
        r.setId(id);
        r.setResult(result);
        return r;
    }

    public static JsonRpcResponseDto err(Object id, int code, String message) {
        JsonRpcResponseDto r = new JsonRpcResponseDto();
        r.setId(id);
        r.setError(new JsonRpcErrorDto(code, message));
        return r;
    }

    public String getJsonrpc() { return jsonrpc; }
    public void setJsonrpc(String jsonrpc) { this.jsonrpc = jsonrpc; }

    public Object getId() { return id; }
    public void setId(Object id) { this.id = id; }

    public Object getResult() { return result; }
    public void setResult(Object result) { this.result = result; }

    public JsonRpcErrorDto getError() { return error; }
    public void setError(JsonRpcErrorDto error) { this.error = error; }
}