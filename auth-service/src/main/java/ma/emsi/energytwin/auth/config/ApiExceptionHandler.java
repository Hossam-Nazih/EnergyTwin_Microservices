package ma.emsi.energytwin.auth.config;

import jakarta.servlet.http.HttpServletRequest;
import ma.emsi.energytwin.common.error.ErrorResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

import java.util.stream.Collectors;

@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<ErrorResponse> status(ResponseStatusException e, HttpServletRequest r) {
        HttpStatus s = HttpStatus.valueOf(e.getStatusCode().value());
        return ResponseEntity.status(s).body(ErrorResponse.of(s.value(), s.getReasonPhrase(), e.getReason(), r.getRequestURI()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ErrorResponse> invalid(MethodArgumentNotValidException e, HttpServletRequest r) {
        String msg = e.getBindingResult().getFieldErrors().stream()
                .map(f -> f.getField() + " " + f.getDefaultMessage()).collect(Collectors.joining("; "));
        return ResponseEntity.badRequest().body(ErrorResponse.of(400, "Bad Request", msg, r.getRequestURI()));
    }
}
