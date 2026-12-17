/*
 * Copyright 2021-22 Ontology Engineering Group, Universidad Politecnica de Madrid, Spain
 *
 *  Licensed under the Apache License, Version 2.0 (the "License");
 *  you may not use this file except in compliance with the License.
 *  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 *
 * Author: Daniel Garijo and Maria Poveda
 */

package fair;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import entities.Check;
import entities.Ontology;
import fair.Benchmarks.CustomBenchmark;
import fair.Benchmarks.URIBenchmark;
import fair.Benchmarks.FileBenchmark;
import org.apache.commons.io.FileUtils;
import org.semanticweb.owlapi.apibinding.OWLManager;
import org.semanticweb.owlapi.formats.TurtleDocumentFormat;
import org.semanticweb.owlapi.model.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import server.FileTooLargeException;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

public class FOOPS {
    private static final Logger logger = LoggerFactory.getLogger(FOOPS.class);

    private final Benchmark checksToRun;
    private Path tmpFolder;
    private final Ontology ontology;

    /**
     * Constructor for running FOOPS! in a single test mode. Useful when invoking the API
     * @param o URI of
     * @param testsToRun arraylist with the ids of the tests to run. A new benchmark
     */
    public FOOPS(String o, ArrayList<String> testsToRun) throws FileTooLargeException {
        initTempFolder();
        try {
            this.ontology = new Ontology(o, false, tmpFolder);
            checksToRun = new CustomBenchmark(ontology, o, testsToRun);
        } catch (FileTooLargeException e) {
            this.removeTemporaryFolders();
            throw e;
        } catch (Exception e) {
            this.removeTemporaryFolders();
            throw e;
        }
    }
    public FOOPS(String o, boolean isFromFile)throws FileTooLargeException {
        try {
            initTempFolder();
            this.ontology = new Ontology(o, isFromFile, tmpFolder);
            if (!isFromFile) {
                checksToRun = new URIBenchmark(ontology, o);
            } else {
                checksToRun = new FileBenchmark(ontology);
            }
        }catch(FileTooLargeException e){
            this.removeTemporaryFolders();
            throw e;
        } catch (Exception e) {
            this.removeTemporaryFolders();
            throw e;
        }
    }

    public Ontology getOntology(){
        return this.ontology;
    }

    private void initTempFolder(){
        tmpFolder = null;
        try {
            tmpFolder = Files.createTempDirectory(Path.of("."), "foops");
        }catch(Exception e){
            logger.error("Could not create temporary folder. Exiting");
            return;
        }
    }


    /**
     * Method for passing all the checks.
     */
    // public void fairTest(){
    //     try {
    //         this.checksToRun.getChecks().forEach(Check::check);
    //     }catch(Exception e){
    //         logger.error("Error with check");
    //     }

    // }
    
    public void fairTest(){
        for (Check c : this.checksToRun.getChecks()) {
            try {
                c.check();
            } catch (Exception e) {
                c.setStatus(Constants.ERROR);
                c.setExplanation("Unexpected error while running the test: " + e.getMessage());
                logger.error("Error running test " + c.getId() + ": " + e.getMessage());
            }
        }
    }

    private float getTotalScore(){
        float totalNum = 0;
        ArrayList<Check> checks = this.checksToRun.getChecks();
        for (Check check : checks) {
            totalNum += (float)check.getTotal_passed_tests()/(float)check.getTotal_tests_run();
        }
        //we divide among the number of checks, as some checks do more tests than others but all
        // are equally important
        return totalNum/checks.size();
    }

    /**
     * This method writes the results as a JSON file using the FOOPS! format
     * More information and example can be found
     * <a href="https://github.com/oeg-upm/fair_ontologies/blob/main/sample.json">here</a>
     */
    public String exportJSON(){
        String license, title, isOntology = "ontology";
        if (this.ontology.getLicense()!=null && !"".equals(ontology.getLicense())){
            license = "\"ontology_license\": \""+this.ontology.getLicense()+"\",\n";
        }else{
            license = "\"ontology_license\": \"unknown\",\n";
        }
        if (this.ontology.getTitle()!=null && !"".equals(ontology.getTitle())){
            title = "\"ontology_title\": \""+this.ontology.getTitle()+"\",\n";
        }else{
            title = "\"ontology_title\": \"unknown\",\n";
        }
        if (this.ontology.isSKOS()){
            isOntology = "skos";
        }

        String parsingError = "";
        if (this.ontology.getParsingError() != null && !"".equals(this.ontology.getParsingError())) {
            parsingError = "\"parsing_error\": \"" + Utils.escapeJson(this.ontology.getParsingError()) + "\",\n";
        }

        String ontologyUri = "unknown";
        if ("".equals(parsingError)
                && this.ontology.getOntologyURI() != null
                && !"".equals(this.ontology.getOntologyURI())) {
            ontologyUri = this.ontology.getOntologyURI();
        }

        String out = "{\n\"ontology_URI\": \""+Utils.escapeJson(ontologyUri)+"\",\n" +
                title +
                license +
                parsingError +
                "\"resource_found\":\""+isOntology+"\",\n" +
                "\"overall_score\":"+this.getTotalScore()+",\n" +
                "\"checks\":";
        Gson gson = new GsonBuilder().
                excludeFieldsWithoutExposeAnnotation().
                setPrettyPrinting().
                create();
        String jsonChecks = gson.toJson(this.checksToRun.getChecks());
        out += jsonChecks +"\n}";
        return out;
    }

    /**
     * This function will return the results of a series of tests according to the FAIR testing resource specification
     * available at <a href="https://w3id/org/ftr">https://w3id/org/ftr</a>
     * @return The JSON-LD corresponding to the execution of a set of tests.
     */
    public String exportJSONLD(){
        // if there is a single check, we return a simple JSONLD from an activity.
        // Otherwise, we return a full test set.
        ArrayList<Check> checks = this.checksToRun.getChecks();
        if(checks.size() == 1){
            Check check = checks.get(0);
            return fillTestResultTemplate(check,true);
        }
        else{
            return fillTestResultSetTemplate();
        }
    }

    /**
     * This method fills in a test result template from the
     * @param check the check with metadata we will use to fill up the template
     * @param fillWithFullMetadata boolean indicating if the template should be filled with full metadata
     *        (i.e., the result is returned by itself) or is part of a result set.
     * @return a filled JSON-LD template from the check metadata
     */
    private String fillTestResultTemplate (Check check, boolean fillWithFullMetadata){
        String template;
        if (fillWithFullMetadata){
            template = Constants.JSON_LD_TEST_TEMPLATE_FULL;
        }else{
            template = Constants.JSON_LD_TEST_TEMPLATE_REDUCED;
        }
        String resultId = "urn:foops:" + java.util.UUID.randomUUID();
        template = template.replace("$TEST_ID",check.getId());
        template = template.replace("$TEST_ABBRV",check.getAbbreviation());
        template = template.replace("$RESULT_ID",resultId);
        template = template.replace("$RESULT_DESCRIPTION",Utils.escapeJson(check.getExplanation()));
        template = template.replace("$RESULT_TITLE",
                "Output from running test: "+check.getAbbreviation()+" ("+ check.getId()+")");
        template = template.replace("$TEST_VERSION", Constants.FOOPS_TEST_VERSION);
        template = template.replace("$RESULT_DATE",""+new Date().toString());
        template = template.replace("$RESULT_VALUE",check.getStatus());// Status should be consistent with pass/fail
        float completion = (float) (check.getTotal_passed_tests() * 100) /check.getTotal_tests_run();
        template = template.replace("$RESULT_COMPLETION",""+completion);
        StringBuilder explanation = new StringBuilder(check.getExplanation());
        ArrayList<String> referenceResources = check.getReference_resources();
        if (referenceResources!=null && !referenceResources.isEmpty()){
            explanation.append(" Evidence: ");
            for (String i:referenceResources){
                explanation.append(i).append("-");
            }
        }
        template = template.replace("$RESULT_LOG",explanation.toString());
        template = template.replace("$TEST_DESCRIPTION",Utils.escapeJson(check.getDescription()));
        template = template.replace("$TEST_TITLE",check.getTitle());
        template = template.replace("$ORIGINAL_RESOURCE",ontology.getOntologyURI());
        return template;
    }

    /**
     * Method that will return a filled template of a test result set
     * @return a JSON-LD serialization of a test result set
     */
    private String fillTestResultSetTemplate (){
        String resultSet = Constants.JSON_LD_TEST_SET_TEMPLATE;
        StringBuilder testResults = new StringBuilder();
        String resultSetId = "urn:foops:" + java.util.UUID.randomUUID();
        for (Check c:this.checksToRun.getChecks()){
            testResults.append(fillTestResultTemplate(c, false)).append(",");
        }
        //remove last comma
        testResults = new StringBuilder(testResults.substring(0, testResults.length() - 1));
        //remove context from test result template
        testResults = new StringBuilder(testResults.toString().replace(Constants.FTR_CONTEXT, ""));
        resultSet = resultSet.replace("$LIST_TEST_RESULTS",testResults);
        resultSet = resultSet.replace("$RESULT_ID",resultSetId);
        resultSet = resultSet.replace("$RESULT_DESCRIPTION",Utils.escapeJson(checksToRun.getDescription()));
        resultSet = resultSet.replace("$ORIGINAL_RESOURCE",ontology.getOntologyURI());
        resultSet = resultSet.replace("$RESULT_TITLE",
                "Results from running FOOPS! tests for benchmark: "+checksToRun.getName());
        resultSet = resultSet.replace("$TEST_VERSION", Constants.FOOPS_TEST_VERSION);
        resultSet = resultSet.replace("$RESULT_DATE",""+new Date().toString());
        return resultSet;
    }


    /**
     * This function will export a summary of the ontology metadata we were able to find.
     * The metadata is normalized (i.e., equivalent properties may be used). Normalization
     * is made according to MOD 2.0 (subsetting the vocabulary)
     * @param outPath: path where the summary will be written to.
     */
    public void exportNormalizedMetadataToRDF(String outPath){
        // Create a mini model where the main entity is the ontology to describe
        try {
            OWLOntologyManager manager = OWLManager.createOWLOntologyManager();
            logger.info("Saving ontology metadata summary to file ");
            IRI ontoURI = IRI.create(this.ontology.getOntologyURI());

            OWLOntology onto = manager.createOntology(ontoURI);
            OWLDataFactory df = manager.getOWLDataFactory();
            // add annotations for each of the properties for which we have a value.
            // all elements get normalized with the selected metadata below
            if (this.ontology.getDescription()!=null){
                Utils.addAnnotationToOntology(df,onto,ontoURI,Constants.PROP_SCHEMA_DESCRIPTION,ontology.getDescription());
            }
            if(this.ontology.getTitle()!=null){
                Utils.addAnnotationToOntology(df,onto,ontoURI,Constants.PROP_SCHEMA_NAME,ontology.getTitle());
            }
            if(this.ontology.getName()!=null){
                Utils.addAnnotationToOntology(df,onto,ontoURI,Constants.PROP_RDFS_LABEL,ontology.getName());
            }
            if(this.ontology.getSupportedMetadata().contains(Constants.FOOPS_NS_URI)){
                Utils.addAnnotationToOntology(df,onto,ontoURI,Constants.PROP_VANN_URI, ontology.getOntologyURI());
            }
            if(this.ontology.getVersionIRI()!=null){
                Utils.addAnnotationToOntology(df,onto,ontoURI,Constants.PROP_OWL_VERSION_IRI, ontology.getVersionIRI());
            }
            if(this.ontology.getVersionInfo()!=null){
                Utils.addAnnotationToOntology(df,onto,ontoURI,Constants.PROP_OWL_VERSION_INFO, ontology.getVersionInfo());
            }
            if(this.ontology.getNamespacePrefix()!=null){
                Utils.addAnnotationToOntology(df,onto,ontoURI,Constants.PROP_VANN_PREFIX, ontology.getNamespacePrefix());
            }
            if(this.ontology.getLicense()!=null){
                Utils.addAnnotationToOntology(df,onto,ontoURI,Constants.PROP_SCHEMA_LICENSE, ontology.getLicense());
            }
            if(this.ontology.getRights()!=null){
                Utils.addAnnotationToOntology(df,onto,ontoURI,Constants.PROP_DC_RIGHTS, ontology.getRights());
            }
            if(this.ontology.getStatus()!=null){
                Utils.addAnnotationToOntology(df,onto,ontoURI,Constants.PROP_BIBO_STATUS, ontology.getStatus());
            }
            if(this.ontology.getPreviousVersion()!=null){
                Utils.addAnnotationToOntology(df,onto,ontoURI,Constants.PROP_OWL_PRIOR_VERSION, ontology.getPreviousVersion());
            }
            if(this.ontology.getCreationDate()!=null){
                Utils.addAnnotationToOntology(df,onto,ontoURI,Constants.PROP_SCHEMA_DATE_CREATED, ontology.getCreationDate());
            }
            if(this.ontology.getModifiedDate()!=null){
                Utils.addAnnotationToOntology(df,onto,ontoURI,Constants.PROP_SCHEMA_DATE_MODIFIED, ontology.getModifiedDate());
            }
            if(this.ontology.getIssuedDate()!=null){
                Utils.addAnnotationToOntology(df,onto,ontoURI,Constants.PROP_DCTERMS_ISSUED, ontology.getIssuedDate());
            }
            if(this.ontology.getSource()!=null){
                Utils.addAnnotationToOntology(df,onto,ontoURI,Constants.PROP_DCTERMS_SOURCE, ontology.getSource());
            }
            if(this.ontology.getBackwardCompatibility()!=null){
                Utils.addAnnotationToOntology(df,onto,ontoURI,Constants.PROP_OWL_BACKWARDS_COMPATIBLE, ontology.getBackwardCompatibility());
            }
            if(this.ontology.getCitation()!=null){
                Utils.addAnnotationToOntology(df,onto,ontoURI,Constants.PROP_SCHEMA_CITATION, ontology.getCitation());
            }
            if(this.ontology.getDoi()!=null){
                Utils.addAnnotationToOntology(df,onto,ontoURI,Constants.PROP_BIBO_DOI, ontology.getDoi());
            }
            if(this.ontology.getLogo()!=null){
                Utils.addAnnotationToOntology(df,onto,ontoURI,Constants.PROP_SCHEMA_LOGO, ontology.getLogo());
            }
            if(this.ontology.getAuthors()!=null && !this.ontology.getAuthors().isEmpty()){
                for(String author: this.ontology.getAuthors()) {
                    Utils.addAnnotationToOntology(df, onto, ontoURI, Constants.PROP_SCHEMA_CREATOR, author);
                }
            }
            if(this.ontology.getContributors()!=null && !this.ontology.getContributors().isEmpty()){
                for(String author: this.ontology.getContributors()) {
                    Utils.addAnnotationToOntology(df, onto, ontoURI, Constants.PROP_SCHEMA_CONTRIBUTOR, author);
                }
            }

            try (FileOutputStream stream = new FileOutputStream(outPath)) {
                onto.saveOntology(new TurtleDocumentFormat(),stream);
            } catch (IOException | OWLOntologyStorageException e) {
                logger.error("Error saving the ontology metadata summary to output file");
            }

        }
        catch(Exception e){
            logger.error("Error when producing the summary " + e.getMessage());
        }

    }

    // public void removeTemporaryFolders(){
    //     try {
    //         FileUtils.deleteDirectory(new File(this.tmpFolder.toString()));
    //         logger.info("Ontology resources released (RAM and Disk).");
    //     }catch(Exception e){
    //         logger.error("Could not delete tmp folder");
    //     }
    // }

    public void removeTemporaryFolders(){
        try {
            // RELEASE MEMORY (RAM)
            if (this.ontology != null && this.ontology.getOntologyModel() != null) {
                OWLOntology model = this.ontology.getOntologyModel();
                OWLOntologyManager manager = model.getOWLOntologyManager();

                if (manager != null) {
                    manager.removeOntology(model);
                }
            }
            // release disk space. Same old removeTemporaryFolders
            if (this.tmpFolder != null) {
                FileUtils.deleteDirectory(new File(this.tmpFolder.toString()));
            }
  
            logger.info("Ontology resources released (RAM and Disk).");
        } catch(Exception e){
            logger.error("Could not delete tmp folder or release memory: " + e.getMessage());
        }
    }


    public static void main(String[] args){
        logger.info("\n\n--FAIR ontologies: validation tests--\n");
        // get the arguments
        String ontology = "", outPath = "";
        boolean isFromFile = false;
        int i = 0;
        while (i < args.length) {
            String s = args[i];
            switch (s) {
                case "-ontFile":
                    ontology = args[i + 1];
                    isFromFile = true;
                    i++;
                    break;
                case "-ontURI":
                    ontology = args[i + 1];
                    i++;
                    break;
                case "-out":
                    outPath = args[i + 1];
                    i++;
                    break;
            default:
                logger.error("Command" + s + " not recognized.");
                logger.info(Constants.HELP_TEXT);
                return;
            }
            i++;
        }
        logger.info("Validating: " + ontology);
        if(outPath.isEmpty()){
            outPath = Constants.DEFAULT_OUT_PATH;
        }
        FOOPS f = null;
        try {
            f = new FOOPS(ontology, isFromFile);
            f.fairTest();
            PrintWriter out = new PrintWriter(outPath);
            out.println(f.exportJSON());
            out.close();
//            f.exportNormalizedMetadataToRDF("test.ttl");
        }catch(Exception e){
            logger.error("Error! "+ e.getMessage());
        }finally{
            if (f != null){
                f.removeTemporaryFolders();
            }
        }
    }

    public String exportBenchmarkScore(String benchmarkId) {
        String template = Constants.JSON_LD_BENCHMARK_SCORE_TEMPLATE;
        String scoreId = "urn:foops:" + java.util.UUID.randomUUID();
        String benchmarkTitle;
        String benchmarkDescription;
        float scoreFloat = getTotalScore() * 100;
        int scoreInt = (int) scoreFloat; 
        int totalPassed = 0;
        int totalRun = 0;

        for (Check c : this.checksToRun.getChecks()) {
            totalPassed += c.getTotal_passed_tests();
            totalRun += c.getTotal_tests_run();
        }

        String log = "The score was obtained as follows: all passed tests are added and divided " +
                "by the total number of tests run. " +
                "Since " + totalPassed + "/" + totalRun + " tests passed, your score is " + scoreInt + "%";

        String testResultSetNoContext = fillTestResultSetTemplate()
            .replace(Constants.FTR_CONTEXT, "");
        template = template.replace("$TEST_RESULT_SET_LIST", testResultSetNoContext);

        template = template.replace("$SCORE_ID", scoreId);
        template = template.replace("$BENCHMARK_ID", benchmarkId);
        template = template.replace("$SCORE_VALUE", String.valueOf(scoreInt));
        template = template.replace("$SCORE_LOG", log);

        if ("ALL".equals(benchmarkId)) {
            benchmarkTitle = "General Benchmark for FAIR Principles";
            benchmarkDescription = "This algorithm represents how each test is scored. "
                    + "All passed tests are added and divided by the total number of tests run.";
        } else if ("PRE".equals(benchmarkId)) {
            benchmarkTitle = "Priority Benchmark for FAIR Principles";
            benchmarkDescription = "This algorithm represents how each test is scored. "
                    + "It only runs the priority FOOPS! tests.";
        } else {
            benchmarkTitle = "Unknown Benchmark";
            benchmarkDescription = "No description available.";
        }

        template = template.replace("$BENCHMARK_TITLE", benchmarkTitle);
        template = template.replace("$BENCHMARK_DESCRIPTION", benchmarkDescription);

        return template;
    }
}

