package com.supportflow.dto;

import java.time.Instant;

public record ApiError(String code, String message, Instant timestamp) {}
