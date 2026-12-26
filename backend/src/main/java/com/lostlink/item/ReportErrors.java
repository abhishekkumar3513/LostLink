package com.lostlink.item;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice(assignableTypes = ReportController.class)
class ReportErrors {
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail invalid() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Check report fields and location.");
    }

    @ExceptionHandler(ResponseStatusException.class)
    ProblemDetail rejected(ResponseStatusException failure) {
        return ProblemDetail.forStatusAndDetail(failure.getStatusCode(), "Report operation could not be completed.");
    }
}
