/**
 * 权限或资源拒绝异常，携带拒绝上下文供全局异常处理与审计使用。
 */
package com.keyforge.common.exception;

import com.keyforge.common.Denial;
import com.keyforge.pojo.enums.ErrorCodeEnum;

public class DeniedException extends ApiException {

    private final Denial denial;

    public DeniedException(ErrorCodeEnum errorCode, String detail, Denial denial) {
        super(errorCode, detail);
        this.denial = denial;
    }

    public Denial denial() {
        return denial;
    }
}
