package com.supportflow.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "Vui lòng nhập tên đăng nhập.")
        @Size(min = 3, max = 32, message = "Tên đăng nhập từ 3 đến 32 ký tự.")
        @Pattern(regexp = "^[a-zA-Z0-9._-]+$", message = "Tên đăng nhập chỉ gồm chữ, số, dấu chấm, gạch dưới, gạch nối.")
        String username,

        @NotBlank(message = "Vui lòng nhập họ tên.")
        @Size(max = 120, message = "Họ tên tối đa 120 ký tự.")
        String fullName,

        @NotBlank(message = "Vui lòng nhập email.")
        @Email(message = "Email không hợp lệ.")
        @Size(max = 120, message = "Email tối đa 120 ký tự.")
        String email,

        @NotBlank(message = "Vui lòng nhập mật khẩu.")
        @Size(min = 6, max = 100, message = "Mật khẩu tối thiểu 6 ký tự.")
        String password,

        @Size(max = 30, message = "Số điện thoại tối đa 30 ký tự.")
        String phone
) {}
