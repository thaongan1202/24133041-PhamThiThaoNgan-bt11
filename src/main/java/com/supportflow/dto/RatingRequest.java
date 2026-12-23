package com.supportflow.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public record RatingRequest(
        @Min(value = 1, message = "Điểm đánh giá từ 1 đến 5.")
        @Max(value = 5, message = "Điểm đánh giá từ 1 đến 5.")
        int score,

        @Size(max = 500, message = "Nhận xét tối đa 500 ký tự.")
        String comment
) {}
