package com.preber.erpitem.item.exception;

import com.preber.erpcommon.web.exception.BusinessException;

public class ItemException extends BusinessException {

    public ItemException(ItemErrorCode errorCode) {
        super(errorCode);
    }
}
