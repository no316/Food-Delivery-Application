package com.midnightmunchies.application.dash;

import com.midnightmunchies.application.UnitOfWork;
import com.midnightmunchies.application.dlv.CourierService;
import com.midnightmunchies.application.ord.AuthorizationException;
import com.midnightmunchies.application.ord.OrderingReset;
import com.midnightmunchies.application.prc.OrderLedgerService;
import com.midnightmunchies.application.reg.AuthenticationRequiredException;
import com.midnightmunchies.application.reg.SessionService;
import com.midnightmunchies.domain.reg.UserAccount;
import com.midnightmunchies.domain.reg.UserRole;
import com.midnightmunchies.technicalservices.ReviewRepository;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class ResetService {
    private final SimulationAccess access;
    private final Optional<? extends OrderingReset> orders;
    private final CourierService delivery;
    private final OrderLedgerService pricing;
    private final SessionService sessions;
    private final ReviewRepository reviews;
    private final UnitOfWork work;

    public ResetService(SimulationAccess access, Optional<? extends OrderingReset> orders, CourierService delivery,
                        OrderLedgerService pricing, SessionService sessions, ReviewRepository reviews) {
        this(access, orders, delivery, pricing, sessions, reviews, UnitOfWork.IMMEDIATE);
    }

    @Autowired
    public ResetService(SimulationAccess access, Optional<? extends OrderingReset> orders, CourierService delivery,
                        OrderLedgerService pricing, SessionService sessions, ReviewRepository reviews, UnitOfWork work) {
        this.work = work;
        this.access = access;
        this.orders = orders;
        this.delivery = delivery;
        this.pricing = pricing;
        this.sessions = sessions;
        this.reviews = reviews;
    }

    public ResetResult resetToInitialState(HttpSession session) {
        requireOperator(session);
        if (orders.isEmpty()) {
            throw new UnsupportedOperationException("Reset is available only in memory catalog mode");
        }
        OrderingReset ord = orders.get();
        return access.reset(() -> {
            // A session may have expired while waiting for existing requests to finish.
            requireOperator(session);
            try {
                work.write(() -> {
                    // In memory, queue persistence is the first fallible step; failure here leaves all state intact.
                    delivery.resetToInitialState();
                    if (!work.undoesFailedWrites()) access.requireRecovery();
                    reviews.clear();
                    pricing.resetToInitialState();
                    ord.resetToInitialState();
                    sessions.resetToInitialState();
                    return null;
                });
                access.restored();
                return new ResetResult("RESET", access.revision(), "Initial simulator state restored.");
            } catch (RuntimeException failure) {
                throw new ResetFailedException(failure);
            }
        });
    }

    private void requireOperator(HttpSession session) {
        UserAccount user;
        try {
            user = session != null && session.getAttribute("authenticatedUser") instanceof UserAccount account
                    ? account : null;
        } catch (IllegalStateException expired) {
            user = null;
        }
        if (user == null) throw new AuthenticationRequiredException("Authentication is required");
        if (user.role() != UserRole.PLATFORM_OPERATOR) {
            throw new AuthorizationException("Only platform operators can reset the simulator");
        }
    }

    public record ResetResult(String status, long revision, String message) { }

    public static class ResetFailedException extends RuntimeException {
        public ResetFailedException(Throwable cause) { super("Reset could not be completed", cause); }
    }
}
