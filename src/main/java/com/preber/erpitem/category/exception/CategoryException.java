package com.preber.erpitem.category.exception;

import com.preber.erpcommon.web.exception.BusinessException;

public class CategoryException extends BusinessException {

    public CategoryException(CategoryErrorCode errorCode) {
        super(errorCode);
    }
}
