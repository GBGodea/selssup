import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;

public class CrptApi {
    
    private static final String BASE_URL = "https://ismp.crpt.ru";
    private static final String CREATE_DOCUMENT_ENDPOINT = "/api/v3/lk/documents/create";
    
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final Semaphore requestSemaphore;
    private final ScheduledExecutorService scheduler;
    private final int requestLimit;
    private final long timeIntervalMillis;

    public CrptApi(TimeUnit timeUnit, int requestLimit) {
        if (requestLimit <= 0) {
            throw new IllegalArgumentException("Request limit must be positive");
        }
        
        this.requestLimit = requestLimit;
        this.timeIntervalMillis = timeUnit.toMillis(1);
        this.requestSemaphore = new Semaphore(requestLimit);
        this.httpClient = HttpClient.newHttpClient();
        this.objectMapper = new ObjectMapper();
        this.scheduler = Executors.newScheduledThreadPool(1);

        scheduler.scheduleAtFixedRate(
            this::restorePermits, 
            timeIntervalMillis, 
            timeIntervalMillis, 
            TimeUnit.MILLISECONDS
        );
    }

    public CreateDocumentResponse createDocument(IntroduceGoodsDocument document, String signature) 
            throws ApiException, InterruptedException {

        requestSemaphore.acquire();
        
        try {
            CreateDocumentRequest request = new CreateDocumentRequest();
            request.documentFormat = "MANUAL";
            request.productDocument = encodeDocument(document);
            request.signature = signature;
            request.type = "LP_INTRODUCE_GOODS";
            
            String requestBody = objectMapper.writeValueAsString(request);

            HttpRequest httpRequest = HttpRequest.newBuilder()
                .uri(URI.create(BASE_URL + CREATE_DOCUMENT_ENDPOINT + "?pg=clothes"))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                .build();

            HttpResponse<String> response = httpClient.send(httpRequest, 
                HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                return objectMapper.readValue(response.body(), CreateDocumentResponse.class);
            } else {
                throw new ApiException("API request failed with status: " + response.statusCode() 
                    + ", body: " + response.body());
            }
            
        } catch (IOException e) {
            throw new ApiException("Failed to serialize/deserialize data", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw e;
        } catch (Exception e) {
            throw new ApiException("API request failed", e);
        }
    }

    private String encodeDocument(IntroduceGoodsDocument document) throws IOException {
        String json = objectMapper.writeValueAsString(document);
        return Base64.getEncoder().encodeToString(json.getBytes());
    }

    private void restorePermits() {
        int availablePermits = requestSemaphore.availablePermits();
        int permitsToAdd = requestLimit - availablePermits;
        if (permitsToAdd > 0) {
            requestSemaphore.release(permitsToAdd);
        }
    }

    public void shutdown() {
        scheduler.shutdown();
    }

    public static class CreateDocumentRequest {
        @JsonProperty("document_format")
        public String documentFormat;
        
        @JsonProperty("product_document") 
        public String productDocument;
        
        @JsonProperty("signature")
        public String signature;
        
        @JsonProperty("type")
        public String type;
    }

    public static class CreateDocumentResponse {
        @JsonProperty("value")
        public String value;
        
        @JsonProperty("code")
        public String code;
        
        @JsonProperty("error_message")
        public String errorMessage;
        
        @JsonProperty("description")
        public String description;
    }

    public static class IntroduceGoodsDocument {
        @JsonProperty("description")
        public Description description;
        
        @JsonProperty("doc_id")
        public String docId;
        
        @JsonProperty("doc_status")
        public String docStatus;
        
        @JsonProperty("doc_type")
        public String docType;
        
        @JsonProperty("importRequest")
        public Boolean importRequest;
        
        @JsonProperty("owner_inn")
        public String ownerInn;
        
        @JsonProperty("participant_inn")
        public String participantInn;
        
        @JsonProperty("producer_inn")
        public String producerInn;
        
        @JsonProperty("production_date")
        @JsonFormat(pattern = "yyyy-MM-dd")
        public LocalDate productionDate;
        
        @JsonProperty("production_type")
        public String productionType;
        
        @JsonProperty("products")
        public List<Product> products;
        
        @JsonProperty("reg_date")
        @JsonFormat(pattern = "yyyy-MM-dd")
        public LocalDate regDate;
        
        @JsonProperty("reg_number")
        public String regNumber;
    }

    public static class Description {
        @JsonProperty("participantInn")
        public String participantInn;
    }

    public static class Product {
        @JsonProperty("certificate_document")
        public String certificateDocument;
        
        @JsonProperty("certificate_document_date")
        @JsonFormat(pattern = "yyyy-MM-dd")
        public LocalDate certificateDocumentDate;
        
        @JsonProperty("certificate_document_number")
        public String certificateDocumentNumber;
        
        @JsonProperty("owner_inn")
        public String ownerInn;
        
        @JsonProperty("producer_inn")
        public String producerInn;
        
        @JsonProperty("production_date")
        @JsonFormat(pattern = "yyyy-MM-dd")
        public LocalDate productionDate;
        
        @JsonProperty("tnved_code")
        public String tnvedCode;
        
        @JsonProperty("uit_code")
        public String uitCode;
        
        @JsonProperty("uitu_code")
        public String uituCode;
    }

    public static class ApiException extends Exception {
        public ApiException(String message) {
            super(message);
        }
        
        public ApiException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}