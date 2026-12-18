package server;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public class TestsListResponse {

    @JsonProperty("@context")
    @Schema(name = "@context", description = "JSON-LD context", example = "https://w3id.org/ftr/context")
    public String context;

    @JsonProperty("@graph")
    @Schema(name = "@graph", description = "List of FOOPS tests")
    public List<TestSummary> graph;

    public static class TestSummary {
        @JsonProperty("@id")
        @Schema(name = "@id", example = "https://w3id.org/foops/test/FIND1")
        public String id;

        @Schema(description = "Test identifier", example = "https://w3id.org/foops/test/FIND1")
        public String identifier;

        @JsonProperty("@type")
        @Schema(name = "@type", example = "Test")
        public String type;

        @Schema(description = "Test description")
        public String description;

        @Schema(description = "Test title")
        public String title;

        @Schema(description = "Endpoint URL")
        public IdObject endpointURL;

        @Schema(description = "Test definition reference")
        public IdObject isDefinedBy;

        @Schema(description = "Landing page")
        public IdObject landingPage;
    }

    public static class IdObject {
        @JsonProperty("@id")
        @Schema(name = "@id", example = "https://w3id.org/foops/test/FIND1")
        public String id;
    }
}