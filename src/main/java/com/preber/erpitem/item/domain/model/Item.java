package com.preber.erpitem.item.domain.model;

import com.preber.erpitem.category.domain.model.Category;
import com.preber.erpitem.global.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "items")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Item extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @Column(nullable = false, unique = true, length = 30)
    private String sku;

    @Column(length = 100)
    private String barcode;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private ItemUnit unit;

    @Column(name = "unit_price", nullable = false)
    private long unitPrice;

    @Column(name = "safety_quantity", nullable = false)
    private long safetyQuantity;

    @Column(nullable = false)
    private boolean active;

    @Version
    @Column(name = "snapshot_version", nullable = false)
    private long snapshotVersion;

    @Builder
    private Item(Category category, String sku, String barcode, String name, String description, ItemUnit unit, long unitPrice, long safetyQuantity) {
        this.category = category;
        this.sku = sku;
        this.barcode = barcode;
        this.name = name;
        this.description = description;
        this.unit = unit;
        this.unitPrice = unitPrice;
        this.safetyQuantity = safetyQuantity;
        this.active = true;
    }

    public void update(Category category, String name, String description, ItemUnit unit,
                       long unitPrice, long safetyQuantity) {
        this.category = category;
        this.name = name;
        this.description = description;
        this.unit = unit;
        this.unitPrice = unitPrice;
        this.safetyQuantity = safetyQuantity;
    }

    public void changeActive(boolean active) {
        this.active = active;
    }
}
