package server;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;

public class TestResultResponse {

    @JsonProperty("@context")
    @Schema(name = "@context", description = "JSON-LD context", example = "https://w3id.org/ftr/context")
    public String context;

    @JsonProperty("@id")
    @Schema(name = "@id", description = "Result identifier", example = "urn:foops:1234")
    public String id;

    @JsonProperty("@type")
    @Schema(name = "@type", description = "Result type", example = "https://w3id.org/ftr#TestResult")
    public String type;

    @Schema(description = "Description of the test result")
    public String description;

    @Schema(description = "Result identifier object")
    public IdObject identifier;

    @Schema(description = "License object")
    public IdObject license;

    @Schema(description = "Title of the test result")
    public String title;

    @Schema(description = "Result value", example = "ok")
    public String value;

    @Schema(description = "Assessed resource")
    public IdObject assessmentTarget;

    @Schema(description = "Completion percentage")
    public ValueObject completion;

    @Schema(description = "Execution log")
    public String log;

    @Schema(description = "Test that produced this result")
    public OutputFromTest outputFromTest;

    @Schema(description = "Generation timestamp")
    public DateTimeObject generatedAtTime;

    public static class IdObject {
        @JsonProperty("@id")
        @Schema(name = "@id", example = "https://w3id.org/example")
        public String id;
    }

    public static class ValueObject {
        @JsonProperty("@value")
        @Schema(name = "@value", example = "100")
        public double value;
    }

    public static class DateTimeObject {
        @JsonProperty("@type")
        @Schema(name = "@type", example = "http://www.w3.org/2001/XMLSchema#dateTime")
        public String type;

        @JsonProperty("@value")
        @Schema(name = "@value", example = "2026-01-01T00:00:00Z")
        public String value;
    }

    public static class OutputFromTest {
        @JsonProperty("@id")
        @Schema(name = "@id", example = "https://w3id.org/foops/test/FIND1")
        public String id;

        @JsonProperty("@type")
        @Schema(name = "@type", example = "Test")
        public String type;

        @Schema(description = "Test description")
        public String description;

        @Schema(description = "Test identifier", example = "https://w3id.org/foops/test/FIND1")
        public String identifier;

        @Schema(description = "Test title")
        public String title;

        @Schema(description = "Test version", example = "0.0.1")
        public String version;

        @Schema(description = "Test definition reference")
        public IdObject isDefinedBy;

        @Schema(description = "Test landing page")
        public IdObject landingPage;
    }
}