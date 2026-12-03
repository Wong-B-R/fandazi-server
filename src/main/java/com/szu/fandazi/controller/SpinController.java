package com.szu.fandazi.controller;
import com.szu.fandazi.common.Result;
import com.szu.fandazi.common.UserContext;
import com.szu.fandazi.dto.*;
import com.szu.fandazi.service.SpinService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
public class SpinController {
    private final SpinService service;
    @PostMapping("/api/spin")
    public ResponseEntity<Result<SpinResult>> spin(@RequestBody SpinRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(Result.ok(service.spin(UserContext.get(),request)));
    }
}
