package com.sfit.dto.tryon;

public class ReplicatePredictionRequest {
    private String version;
    private ReplicateInput input;

    public ReplicatePredictionRequest() {}

    public ReplicatePredictionRequest(String version, ReplicateInput input) {
        this.version = version;
        this.input = input;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private String version;
        private ReplicateInput input;

        public Builder version(String version) { this.version = version; return this; }
        public Builder input(ReplicateInput input) { this.input = input; return this; }
        public ReplicatePredictionRequest build() { return new ReplicatePredictionRequest(version, input); }
    }

    public String getVersion() { return version; }
    public void setVersion(String version) { this.version = version; }
    public ReplicateInput getInput() { return input; }
    public void setInput(ReplicateInput input) { this.input = input; }
}
