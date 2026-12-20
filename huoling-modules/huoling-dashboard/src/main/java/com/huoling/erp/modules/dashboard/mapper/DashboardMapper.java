package com.huoling.erp.modules.dashboard.mapper;

import com.huoling.erp.modules.dashboard.dto.DashboardCounts;
import com.huoling.erp.modules.dashboard.dto.LoginTrendRow;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 首页统计，只读聚合查询
 */
public interface DashboardMapper {

    /** 各项计数，一次往返查出 */
    DashboardCounts selectCounts(@Param("todayStart") LocalDateTime todayStart);

    /** 自 begin 起每天的登录成功/失败次数，只返回有数据的日期 */
    List<LoginTrendRow> selectLoginTrend(@Param("begin") LocalDateTime begin);

}
