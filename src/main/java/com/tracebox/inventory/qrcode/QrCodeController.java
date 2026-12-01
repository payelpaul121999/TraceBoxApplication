package com.tracebox.inventory.qrcode;

import com.tracebox.inventory.common.response.ApiResponse;
import com.tracebox.inventory.qrcode.dto.QrCodeResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin - QR Codes")
public class QrCodeController {

    private final QrCodeService qrCodeService;

    public QrCodeController(QrCodeService qrCodeService) {
        this.qrCodeService = qrCodeService;
    }

    /** Generate a QR code; pass ?regenerate=true to replace an existing active one. */
    @PostMapping("/items/{itemId}/qr")
    public ResponseEntity<ApiResponse<QrCodeResponse>> generate(
            @PathVariable Long itemId,
            @RequestParam(defaultValue = "false") boolean regenerate) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("QR code generated", qrCodeService.generate(itemId, regenerate)));
    }

    /** QR code details/history of an item (newest first, includes deactivated codes). */
    @GetMapping("/items/{itemId}/qr")
    public ApiResponse<List<QrCodeResponse>> list(@PathVariable Long itemId) {
        return ApiResponse.ok(qrCodeService.listForItem(itemId));
    }

    @GetMapping("/qr/{qrId}/download")
    public ResponseEntity<byte[]> download(@PathVariable Long qrId) {
        QrCodeService.QrImageFile file = qrCodeService.download(qrId);
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(file.filename()).build().toString())
                .cacheControl(CacheControl.noStore())
                .body(file.content());
    }

    @PatchMapping("/qr/{qrId}/deactivate")
    public ApiResponse<QrCodeResponse> deactivate(@PathVariable Long qrId) {
        return ApiResponse.ok("QR code deactivated", qrCodeService.deactivate(qrId));
    }
}
