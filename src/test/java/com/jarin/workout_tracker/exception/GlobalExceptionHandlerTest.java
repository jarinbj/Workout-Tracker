package com.jarin.workout_tracker.exception;

import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void handleValidationErrors_includesFieldAndGlobalObjectErrors() throws Exception {
        BeanPropertyBindingResult bindingResult = new BeanPropertyBindingResult(new Object(), "logSetRequest");
        bindingResult.addError(new FieldError("logSetRequest", "weightLbs", "must be less than or equal to 9999.99"));
        bindingResult.addError(new ObjectError("logSetRequest", "At least one metric must be provided."));

        Method sampleMethod = GlobalExceptionHandlerTest.class.getDeclaredMethod("dummyEndpoint", Object.class);
        MethodParameter parameter = new MethodParameter(sampleMethod, 0);
        MethodArgumentNotValidException ex = new MethodArgumentNotValidException(parameter, bindingResult);

        ProblemDetail detail = handler.handleValidationErrors(ex);

        assertEquals(HttpStatus.BAD_REQUEST.value(), detail.getStatus());
        assertEquals("Validation Failed", detail.getTitle());
        @SuppressWarnings("unchecked")
        Map<String, String> errors = (Map<String, String>) detail.getProperties().get("errors");
        assertNotNull(errors);
        assertEquals("must be less than or equal to 9999.99", errors.get("weightLbs"));
        assertEquals("At least one metric must be provided.", errors.get("logSetRequest"));
    }

    @Test
    void handleMissingServletRequestParameter_returnsBadRequestProblemDetail() {
        MissingServletRequestParameterException ex = new MissingServletRequestParameterException("weekStart", "LocalDate");

        ProblemDetail detail = handler.handleMissingServletRequestParameter(ex);

        assertEquals(HttpStatus.BAD_REQUEST.value(), detail.getStatus());
        assertEquals("Missing Parameter", detail.getTitle());
        assertEquals("Required parameter 'weekStart' is missing.", detail.getDetail());
    }

    @Test
    void handleMediaTypeNotSupported_withAndWithoutContentType_returns415ProblemDetail() {
        HttpMediaTypeNotSupportedException withType = new HttpMediaTypeNotSupportedException(
                MediaType.TEXT_PLAIN,
                List.of(MediaType.APPLICATION_JSON)
        );
        ProblemDetail withTypeDetail = handler.handleMediaTypeNotSupported(withType);

        assertEquals(HttpStatus.UNSUPPORTED_MEDIA_TYPE.value(), withTypeDetail.getStatus());
        assertEquals("Unsupported Media Type", withTypeDetail.getTitle());
        assertEquals("Content type 'text/plain' is not supported.", withTypeDetail.getDetail());

        HttpMediaTypeNotSupportedException withoutType = new HttpMediaTypeNotSupportedException("Unsupported");
        ProblemDetail withoutTypeDetail = handler.handleMediaTypeNotSupported(withoutType);

        assertEquals(HttpStatus.UNSUPPORTED_MEDIA_TYPE.value(), withoutTypeDetail.getStatus());
        assertEquals("Content type is not supported.", withoutTypeDetail.getDetail());
    }

    @Test
    void handleMediaTypeNotAcceptable_returns406ProblemDetailWithProblemJsonContentType() {
        HttpMediaTypeNotAcceptableException ex = new HttpMediaTypeNotAcceptableException(List.of(MediaType.APPLICATION_JSON));

        ResponseEntity<ProblemDetail> response = handler.handleMediaTypeNotAcceptable(ex);

        assertEquals(HttpStatus.NOT_ACCEPTABLE, response.getStatusCode());
        assertEquals(MediaType.APPLICATION_PROBLEM_JSON, response.getHeaders().getContentType());
        assertNotNull(response.getBody());
        assertEquals(HttpStatus.NOT_ACCEPTABLE.value(), response.getBody().getStatus());
        assertEquals("Not Acceptable", response.getBody().getTitle());
        assertEquals("Requested media type is not acceptable.", response.getBody().getDetail());
    }

    @SuppressWarnings("unused")
    private void dummyEndpoint(Object payload) {
    }
}
