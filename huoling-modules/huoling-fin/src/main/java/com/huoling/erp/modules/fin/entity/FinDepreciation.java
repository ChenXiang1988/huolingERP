package com.huoling.erp.modules.fin.entity;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.huoling.erp.common.base.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("fin_depreciation")
public class FinDepreciation extends BaseEntity {

    private Integer period;

    private Long assetId;

    private BigDecimal amount;

    private Long voucherId;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Long createBy;

    @TableField(exist = false)
    private String assetCode;

    @TableField(exist = false)
    private String assetName;

    /** 资产所属部门 ID（仅服务端用于回填 deptName，前端不需要） */
    @TableField(exist = false)
    private Long deptId;

    @TableField(exist = false)
    private String deptName;

    @TableField(exist = false)
    private String voucherNo;
}
