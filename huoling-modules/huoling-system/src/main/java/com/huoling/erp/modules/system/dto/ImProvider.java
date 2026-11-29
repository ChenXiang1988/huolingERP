package com.huoling.erp.modules.system.dto;

import com.huoling.erp.modules.system.im.ImPlatform;

/** 登录页显示的第三方登录方式 */
public record ImProvider(ImPlatform platform, String label) {
}
