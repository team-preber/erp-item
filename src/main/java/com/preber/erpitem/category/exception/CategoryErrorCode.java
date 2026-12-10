package com.preber.erpitem.category.exception;

import com.preber.erpcommon.web.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum CategoryErrorCode implements ErrorCode {
    CATEGORY_NOT_FOUND(HttpStatus.NOT_FOUND, "CATEGORY_NOT_FOUND", "분류를 찾을 수 없습니다."),
    CATEGORY_CODE_DUPLICATE(HttpStatus.CONFLICT, "CATEGORY_CODE_DUPLICATE", "이미 사용 중인 분류 코드입니다."),
    CATEGORY_CYCLE(HttpStatus.BAD_REQUEST, "CATEGORY_CYCLE", "자기 자신이나 하위 분류를 상위 분류로 지정할 수 없습니다."),
    CATEGORY_IN_USE(HttpStatus.CONFLICT, "CATEGORY_IN_USE", "부품이 등록된 분류는 계층을 바꾸거나 하위 분류를 둘 수 없습니다."),
    CATEGORY_DEPTH_EXCEEDED(HttpStatus.BAD_REQUEST, "CATEGORY_DEPTH_EXCEEDED", "분류는 대분류와 중분류 두 단계까지만 만들 수 있습니다.");

    private final HttpStatus status;
    private final String code;
    private final String message;
}
