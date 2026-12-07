package com.jezielcarmo.pixcharges.charge;

import com.jezielcarmo.pixcharges.charge.ChargeDtos.ChargeResponse;
import com.jezielcarmo.pixcharges.charge.ChargeDtos.CreateChargeRequest;
import com.jezielcarmo.pixcharges.pix.QrCodeRenderer;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/charges")
@Tag(name = "Cobranças Pix")
public class ChargeController {

    private final ChargeService service;
    private final QrCodeRenderer qrCode;

    public ChargeController(ChargeService service, QrCodeRenderer qrCode) {
        this.service = service;
        this.qrCode = qrCode;
    }

    @PostMapping
    @Operation(summary = "Cria uma cobrança Pix (idempotente pelo cabeçalho Idempotency-Key)")
    public ResponseEntity<ChargeResponse> create(
            @RequestHeader("Idempotency-Key") @Size(min = 8, max = 64) String idempotencyKey,
            @Valid @RequestBody CreateChargeRequest request) {
        ChargeService.CreateResult result = service.create(idempotencyKey, request);
        ChargeResponse body = ChargeResponse.from(result.charge());
        if (!result.created()) {
            return ResponseEntity.ok().header("Idempotent-Replayed", "true").body(body);
        }
        return ResponseEntity.created(URI.create("/charges/" + body.id())).body(body);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulta uma cobrança")
    public ChargeResponse get(@PathVariable UUID id) {
        return ChargeResponse.from(service.get(id));
    }

    @GetMapping(value = "/{id}/qrcode", produces = MediaType.IMAGE_PNG_VALUE)
    @Operation(summary = "QR Code da cobrança em PNG")
    public ResponseEntity<byte[]> qrCode(@PathVariable UUID id) {
        byte[] png = qrCode.toPng(service.get(id).getPixCopyPaste());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.IMAGE_PNG).body(png);
    }

    @PostMapping("/{id}/pay")
    @Operation(summary = "Simula a confirmação do pagamento pelo PSP (ambiente de demonstração)")
    public ChargeResponse pay(@PathVariable UUID id) {
        return ChargeResponse.from(service.pay(id));
    }

    @PostMapping("/{id}/cancel")
    @Operation(summary = "Cancela uma cobrança pendente")
    public ChargeResponse cancel(@PathVariable UUID id) {
        return ChargeResponse.from(service.cancel(id));
    }

    @PostMapping("/expire-overdue")
    @Operation(summary = "Força a expiração das cobranças vencidas (o agendador também faz isso a cada minuto)")
    public ResponseEntity<Void> expireOverdue() {
        service.expireOverdue(500);
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }
}
