package com.midnightmunchies.technicalservices.postgres;

import com.midnightmunchies.application.UnitOfWork;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;

import java.lang.reflect.Method;
import java.lang.reflect.UndeclaredThrowableException;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Runs every API request as one unit of work. The controllers turn failures into error responses
 * instead of throwing, so an error response also discards the request's changes.
 */
@Aspect
public class RequestTransactions {

    /** POST requests that only read. */
    private static final Set<String> READING_COMMANDS = Set.of("AuthController.login", "AuthController.logout");
    /** GET requests that write: opening the courier dashboard creates the courier's record. */
    private static final Set<String> WRITING_QUERIES = Set.of("CourierController.dashboard");

    private final UnitOfWork work;

    public RequestTransactions(UnitOfWork work) {
        this.work = work;
    }

    // The reset command manages its own transaction inside its exclusive simulator lock.
    @Around("execution(public org.springframework.http.ResponseEntity com.midnightmunchies.application..*(..))"
            + " && within(@org.springframework.web.bind.annotation.RestController *)"
            + " && !within(com.midnightmunchies.application.dash.ResetController)"
            + " && (@annotation(org.springframework.web.bind.annotation.GetMapping)"
            + " || @annotation(org.springframework.web.bind.annotation.PostMapping)"
            + " || @annotation(org.springframework.web.bind.annotation.PutMapping)"
            + " || @annotation(org.springframework.web.bind.annotation.PatchMapping)"
            + " || @annotation(org.springframework.web.bind.annotation.DeleteMapping))")
    public Object inTransaction(ProceedingJoinPoint call) {
        Method method = ((MethodSignature) call.getSignature()).getMethod();
        String name = method.getDeclaringClass().getSimpleName() + "." + method.getName();
        boolean reads = method.isAnnotationPresent(GetMapping.class)
                ? !WRITING_QUERIES.contains(name) : READING_COMMANDS.contains(name);
        Supplier<Object> request = () -> proceed(call);
        return reads ? work.read(request) : work.write(request, RequestTransactions::isError);
    }

    private static boolean isError(Object result) {
        return result instanceof ResponseEntity<?> response && response.getStatusCode().isError();
    }

    private static Object proceed(ProceedingJoinPoint call) {
        try {
            return call.proceed();
        } catch (RuntimeException | Error exception) {
            throw exception;
        } catch (Throwable checked) {
            throw new UndeclaredThrowableException(checked);
        }
    }
}
