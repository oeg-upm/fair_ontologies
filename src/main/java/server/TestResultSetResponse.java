package server;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public class TestResultSetResponse {

    @JsonProperty("@context")
    @Schema(name = "@context", description = "JSON-LD context", example = "https://w3id.org/ftr/context")
    public String context;

    @JsonProperty("@id")
    @Schema(name = "@id", description = "Result set identifier", example = "urn:foops:1234")
    public String id;

    @JsonProperty("@type")
    @Schema(name = "@type", description = "Result set type", example = "https://w3id.org/ftr#TestResultSet")
    public String type;

    @Schema(description = "Description of the result set")
    public String description;

    @Schema(description = "Result set identifier object")
    public IdObject identifier;

    @Schema(description = "Assessed resource")
    public IdObject assessmentTarget;

    @Schema(description = "License object")
    public IdObject license;

    @Schema(description = "Title of the result set")
    public String title;

    @Schema(description = "Test suite version", example = "0.0.1")
    public String version;

    @Schema(description = "Generation timestamp")
    public DateTimeObject generatedAtTime;

    @Schema(description = "List of test results included in this set")
    public List<TestResultResponse> hadMember;

    public static class IdObject {
        @JsonProperty("@id")
        @Schema(name = "@id", example = "https://w3id.org/example")
        public String id;
    }

    public static class DateTimeObject {
        @JsonProperty("@type")
        @Schema(name = "@type", example = "http://www.w3.org/2001/XMLSchema#dateTime")
        public String type;

        @JsonProperty("@value")
        @Schema(name = "@value", example = "2026-01-01T00:00:00Z")
        public String value;
    }
}