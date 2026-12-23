package com.yourapp.expenseinvoice.document;

import com.yourapp.expenseinvoice.common.entity.TenantAwareEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "tenant_branding")
@Getter
@Setter
@NoArgsConstructor
public class TenantBranding extends TenantAwareEntity {

    @Column(length = 500)
    private String address;

    private byte[] logo;

    @Column(name = "logo_content_type", length = 50)
    private String logoContentType;
}
