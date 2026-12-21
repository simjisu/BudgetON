package com.budgeton.common.dto;

/** code는 오류 코드 또는 REQUIRED·TOO_LONG·OUT_OF_RANGE·FORMAT */
public record FieldErrorDto(String field, String message, String code) {
}
