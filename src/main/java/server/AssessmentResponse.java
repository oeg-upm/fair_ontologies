package server;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public class AssessmentResponse {

    @Schema(description = "URI of the assessed ontology", example = "https://w3id.org/example")
    public String ontology_URI;

    @Schema(description = "Title of the ontology", example = "Example Ontology")
    public String ontology_title;

    @Schema(description = "License of the ontology", example = "http://creativecommons.org/licenses/by/2.0/")
    public String ontology_license;

    @Schema(description = "Type of resource found", example = "ontology")
    public String resource_found;

    @Schema(description = "Overall FOOPS score", example = "0.78")
    public double overall_score;

    @Schema(description = "List of checks executed by FOOPS")
    public List<CheckResponse> checks;
}