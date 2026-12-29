package de.ibikus.appa.charon.dto;

public class InvokeResponseDto {

    private String tool;
    private String status;
    private Object result;

    public InvokeResponseDto() {
    }

    public String getTool() {
        return tool;
    }

    public void setTool(String tool) {
        this.tool = tool;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Object getResult() {
        return result;
    }

    public void setResult(Object result) {
        this.result = result;
    }
}