package com.example.toolbox.controller;

import com.example.toolbox.dto.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/**
 * 把上传超限统一成 413 + 业务 JSON，前端据此提示「录音太大了」。
 * 不加这层时 Spring 会抛 500，前端只能显示一个没有信息量的状态码。
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    @ResponseStatus(HttpStatus.PAYLOAD_TOO_LARGE)
    public ApiResponse<Void> uploadTooLarge() {
        return ApiResponse.fail("录音太大了，请缩短时长");
    }
}
