package org.wattscope.web;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.*;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;

@RestControllerAdvice
public class ApiErrors {
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String,Object>> handle(Exception cause, HttpServletRequest request) {
        Failure problem = switch (cause) {
            case Failure f -> f;
            case MaxUploadSizeExceededException e -> new Failure(413,"UPLOAD_LIMIT","Upload exceeds the permitted size.");
            case MultipartException e -> new Failure(400,"INVALID_MULTIPART","Cannot read multipart request.");
            case DuplicateKeyException e -> new Failure(409,"DUPLICATE_ID","This identifier is already in use.");
            case org.springframework.http.converter.HttpMessageNotReadableException e -> new Failure(400,"INVALID_JSON","Invalid JSON body.");
            case ErrorResponse e -> {
                int status = e.getStatusCode().value();
                yield new Failure(status, switch (status) {
                    case 404 -> "NOT_FOUND";
                    case 415 -> "UNSUPPORTED_MEDIA_TYPE";
                    default -> "HTTP_" + status;
                }, HttpStatus.valueOf(status).getReasonPhrase());
            }
            default -> new Failure(500,"INTERNAL_ERROR","An internal error occurred.");
        };
        if (problem.status == 500)
            org.slf4j.LoggerFactory.getLogger(ApiErrors.class).error("requestId={} exception={}", request.getAttribute("requestId"), cause.getClass().getName());
        return ResponseEntity.status(problem.status).contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(problem.body(String.valueOf(request.getAttribute("requestId"))));
    }
}
