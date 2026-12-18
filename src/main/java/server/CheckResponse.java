package server;

import io.swagger.v3.oas.annotations.media.Schema;

public class CheckResponse {

    @Schema(description = "Check identifier", example = "CN1")
    public String id;

    @Schema(description = "FAIR principle identifier", example = "A1")
    public String principle_id;

    @Schema(description = "FAIR category", example = "Accessible")
    public String category_id;

    @Schema(description = "Check status", example = "ok")
    public String status;

    @Schema(description = "Short title of the check", example = "Content negotiation for RDF and HTML")
    public String title;

    @Schema(description = "Explanation of the result", example = "Ontology available in: HTML, RDF")
    public String explanation;

    @Schema(description = "Description of what the check evaluates")
    public String description;

    @Schema(description = "Number of tests passed", example = "2")
    public int total_passed_tests;

    @Schema(description = "Total number of tests run", example = "2")
    public int total_tests_run;
}