package com.roomscanner.pp.account.registration;

import com.roomscanner.pp.account.activation.ActivationDeliveryService;
import com.roomscanner.pp.account.activation.ActivationService;
import com.roomscanner.pp.account.identity.LoginIdentifiers;
import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import com.roomscanner.pp.common.error.ErrorDetail;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Public registration and activation endpoints. Responses never include the raw activation token. */
@RestController
@RequestMapping(path = "/auth", consumes = MediaType.APPLICATION_JSON_VALUE)
class RegistrationController {

    private final RegistrationService registration;
    private final ActivationService activation;
    private final ActivationDeliveryService delivery;

    RegistrationController(RegistrationService registration, ActivationService activation,
            ActivationDeliveryService delivery) {
        this.registration = registration;
        this.activation = activation;
        this.delivery = delivery;
    }

    /** Returns accepted for a saved pending registration, not for confirmed email delivery. */
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void register(@RequestBody LocalRegistration input) {
        delivery.deliver(registration.register(input));
    }

    @PostMapping("/activate/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void confirm(@RequestBody Confirmation input) {
        if (!activation.confirm(input.shardNo(), input.token())) {
            throw new ApiException(CommonErrorCode.VALIDATION_ERROR, "This activation link is invalid or no longer usable.");
        }
    }

    /** Uses the same response for every syntactically valid address, regardless of account or mail status. */
    @PostMapping("/activate/resend")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void resend(@RequestBody Resend input) {
        if (LoginIdentifiers.normalizeEmail(input.email()).isEmpty()) {
            throw new ApiException(CommonErrorCode.VALIDATION_ERROR, "Invalid activation email address.",
                    List.of(new ErrorDetail("email", "Enter the email address used to register.")));
        }
        delivery.resend(input.email());
    }

    record Confirmation(Integer shardNo, String token) {
        @Override
        public String toString() {
            return "ActivationConfirmation[redacted]";
        }
    }

    record Resend(String email) { }
}
