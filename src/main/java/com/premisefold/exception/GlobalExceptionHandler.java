package com.premisefold.exception;

import com.premisefold.ai.AnalysisFailure;
import com.premisefold.dto.ApiErrorResponse;
import jakarta.persistence.PersistenceException;
import javax.sql.DataSource;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.jdbc.CannotGetJdbcConnectionException;
import org.springframework.transaction.TransactionException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import tools.jackson.core.JacksonException;

import java.sql.SQLException;
import java.sql.SQLTransientConnectionException;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {
    private final DataSource dataSource;

    public GlobalExceptionHandler(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception failure, Object body, HttpHeaders headers,
                                                               HttpStatusCode code, WebRequest request) {
        HttpStatus status = HttpStatus.valueOf(code.value());
        Map<String, String> fields = new TreeMap<>();
        String message = switch (status) {
            case BAD_REQUEST -> "Request validation failed.";
            case NOT_FOUND -> "Check the API path.";
            case METHOD_NOT_ALLOWED -> "Use a supported HTTP method.";
            case UNSUPPORTED_MEDIA_TYPE -> "Send Content-Type application/json.";
            default -> status.getReasonPhrase();
        };
        if (failure instanceof MethodArgumentNotValidException invalid) {
            invalid.getBindingResult().getFieldErrors().forEach(error -> {
                String field = error.getField().replace('[', '.').replace("]", "");
                fields.putIfAbsent(safePath(field), Objects.toString(error.getDefaultMessage(), "Invalid value."));
            });
        } else if (failure instanceof MethodArgumentTypeMismatchException mismatch) {
            fields.put(safePath(mismatch.getName()), "Supply a whole number.");
        } else if (failure instanceof HttpMessageNotReadableException unreadable) {
            String field = jsonField(unreadable);
            String correction = field.startsWith("ratings.") ? "Supply a whole JSON number from 0 to 10."
                    : "Check the JSON syntax, field names and value types.";
            fields.put(field, unreadable.getCause() == null ? "Supply a JSON request body." : correction);
        }
        return response(status, headers, message, fields);
    }

    private static String jsonField(HttpMessageNotReadableException error) {
        if (error.getCause() instanceof JacksonException json) {
            String path = json.getPath().stream().map(JacksonException.Reference::getPropertyName)
                    .filter(Objects::nonNull).collect(Collectors.joining("."));
            return safePath(path);
        }
        return "body";
    }

    private static String safePath(String field) {
        return field.matches("(ratings[.])?[a-zA-Z][a-zA-Z0-9]{0,63}") ? field : "body";
    }

    @ExceptionHandler(InvalidInputException.class)
    public ResponseEntity<Object> invalidInput(InvalidInputException failure) {
        String field = failure.field().equals("name") ? "startupName" : failure.field();
        return response(HttpStatus.BAD_REQUEST, HttpHeaders.EMPTY, "Request validation failed.",
                Map.of(safePath(field), failure.getMessage()));
    }

    @ExceptionHandler(AnalysisFailure.class)
    public ResponseEntity<Object> analysis(AnalysisFailure failure) {
        HttpHeaders headers = new HttpHeaders();
        if (failure.kind() == AnalysisFailure.Kind.LIMITED) {
            headers.set(HttpHeaders.RETRY_AFTER, "60");
        }
        return response(failure.status(), headers, failure.getMessage(), failure.fieldErrors());
    }

    @ExceptionHandler(EvaluationNotFoundException.class)
    public ResponseEntity<Object> missing(EvaluationNotFoundException failure) {
        return response(HttpStatus.NOT_FOUND, HttpHeaders.EMPTY, failure.getMessage(), Map.of());
    }

    @ExceptionHandler({DataAccessException.class, TransactionException.class, PersistenceException.class})
    public ResponseEntity<Object> persistence(Exception failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            String state = cause instanceof SQLException sql ? Objects.toString(sql.getSQLState(), "") : "";
            if (state.equals("23505") || state.equals("23503")) {
                return response(HttpStatus.CONFLICT, HttpHeaders.EMPTY,
                        "The operation conflicts with stored data.", Map.of());
            }
            if (cause instanceof CannotGetJdbcConnectionException || cause instanceof SQLTransientConnectionException
                    || state.startsWith("08") || state.startsWith("57P0") || state.equals("53300")) {
                return unavailable();
            }
        }
        // A failed rollback can hide the original connection error. Check once without replaying the write.
        try (var connection = dataSource.getConnection()) {
            if (!connection.isValid(2)) {
                return unavailable();
            }
        } catch (SQLException disconnected) {
            return unavailable();
        }
        logger.error("Persistence operation failed with " + failure.getClass().getSimpleName());
        return response(HttpStatus.INTERNAL_SERVER_ERROR, HttpHeaders.EMPTY,
                "Unable to complete the storage operation.", Map.of());
    }

    private static ResponseEntity<Object> unavailable() {
        return response(HttpStatus.SERVICE_UNAVAILABLE, HttpHeaders.EMPTY,
                "Storage is temporarily unavailable.", Map.of());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> unexpected(Exception failure) {
        logger.error("Unexpected failure during API processing", failure);
        return response(HttpStatus.INTERNAL_SERVER_ERROR, HttpHeaders.EMPTY, "Unable to process this request.", Map.of());
    }

    private static ResponseEntity<Object> response(HttpStatus status, HttpHeaders headers,
                                                    String message, Map<String, String> fields) {
        var error = new ApiErrorResponse(status.value(), status.getReasonPhrase(), message, fields);
        return new ResponseEntity<>(error, headers, status);
    }
}
