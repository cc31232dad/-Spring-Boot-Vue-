package com.agromall.platform.infrastructure;

import com.agromall.platform.api.ProcurementEventView;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import java.util.List;

@Mapper
public interface PlatformProcurementEventMapper {
    @Insert("""
            INSERT INTO platform_procurement_event
                (procurement_id, action, from_status, to_status, operator_id, note)
            VALUES (#{id}, #{action}, #{fromStatus}, #{toStatus}, #{operatorId}, #{note})
            """)
    void record(@Param("id") long procurementId, @Param("action") String action,
                @Param("fromStatus") String fromStatus, @Param("toStatus") String toStatus,
                @Param("operatorId") long operatorId, @Param("note") String note);

    @Select("""
            SELECT e.id, e.action, e.from_status AS fromStatus, e.to_status AS toStatus,
                   e.operator_id AS operatorId, u.username AS operatorName, e.note,
                   e.created_at AS createdAt
            FROM platform_procurement_event e
            LEFT JOIN users u ON u.id=e.operator_id
            WHERE e.procurement_id=#{id}
            ORDER BY e.id
            """)
    List<ProcurementEventView> history(@Param("id") long procurementId);
}
