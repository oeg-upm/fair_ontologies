package server;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;

public class BenchmarkScoreResponse {

    @JsonProperty("@context")
    @Schema(name = "@context", description = "JSON-LD context", example = "https://w3id.org/ftr/context")
    public String context;

    @JsonProperty("@id")
    @Schema(name = "@id", description = "Score identifier", example = "urn:foops:1234")
    public String id;

    @JsonProperty("@type")
    @Schema(name = "@type", description = "Result type", example = "https://w3id.org/ftr#BenchmarkScore")
    public String type;

    @Schema(description = "Algorithm that produced the score")
    public ScoringAlgorithm outputFromAlgorithm;

    @Schema(description = "Benchmark score value", example = "85")
    public int value;

    @Schema(description = "Score calculation log")
    public String log;

    @Schema(description = "Test results used to compute the score")
    public TestResultSetResponse scoredTestResults;

    public static class ScoringAlgorithm {
        @JsonProperty("@id")
        @Schema(name = "@id", example = "https://w3id.org/foops/algorithm/ALL")
        public String id;

        @JsonProperty("@type")
        @Schema(name = "@type", example = "https://w3id.org/ftr#ScoringAlgorithm")
        public String type;

        @Schema(description = "Algorithm title")
        public String title;

        @Schema(description = "Algorithm description")
        public String description;
    }
}