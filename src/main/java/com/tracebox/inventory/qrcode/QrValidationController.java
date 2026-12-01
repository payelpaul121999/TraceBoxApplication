package com.tracebox.inventory.qrcode;

import com.tracebox.inventory.common.response.ApiResponse;
import com.tracebox.inventory.qrcode.dto.QrValidateRequest;
import com.tracebox.inventory.qrcode.dto.QrValidationResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/user/qr")
@PreAuthorize("hasRole('USER')")
@Tag(name = "User - QR Scanning")
public class QrValidationController {

    private final QrValidationService validationService;

    public QrValidationController(QrValidationService validationService) {
        this.validationService = validationService;
    }

    /** Called by the Android app right after a scan. */
    @PostMapping("/validate")
    public ApiResponse<QrValidationResponse> validate(@Valid @RequestBody QrValidateRequest request) {
        return ApiResponse.ok("QR code is valid", validationService.validate(request.qrToken()));
    }
}
