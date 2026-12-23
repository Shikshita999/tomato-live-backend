package com.tomato.live.controller;

import com.tomato.live.dto.SupportDtos.SupportAskRequest;
import com.tomato.live.dto.SupportDtos.SupportAskResponse;
import com.tomato.live.support.SupportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/support")
@Tag(name = "AI Support", description = "Grounded database-backed support assistant and delay classifier")
public class SupportController {

    private final SupportService supportService;

    public SupportController(SupportService supportService) {
        this.supportService = supportService;
    }

    @PostMapping("/ask")
    @Operation(summary = "Ask about order status or delay reason using live database state")
    public ResponseEntity<SupportAskResponse> ask(@Valid @RequestBody SupportAskRequest request) {
        return ResponseEntity.ok(supportService.ask(request));
    }
}
