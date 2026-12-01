package com.agromall.aftersale.infrastructure;

import com.agromall.aftersale.domain.AfterSale;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface AfterSaleMapper extends BaseMapper<AfterSale> {
    @Select("SELECT * FROM after_sales WHERE id=#{id} FOR UPDATE")
    AfterSale selectByIdForUpdate(@Param("id") Long id);

    default AfterSale findByOrder(Long orderId) {
        return selectOne(Wrappers.<AfterSale>lambdaQuery().eq(AfterSale::getOrderId, orderId));
    }

    default List<AfterSale> findByBuyer(Long buyerId) {
        return selectList(Wrappers.<AfterSale>lambdaQuery()
                .eq(AfterSale::getBuyerId, buyerId).orderByDesc(AfterSale::getCreatedAt));
    }

    default List<AfterSale> findAllOrdered() {
        return selectList(Wrappers.<AfterSale>lambdaQuery().orderByDesc(AfterSale::getCreatedAt));
    }
}
