package com.sfit.dto.checkout;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

public class CheckoutRequest {

    @NotEmpty(message = "Cart cannot be empty")
    @Valid
    private List<CheckoutItemDto> items;

    private CheckoutCustomerDto customer;

    public CheckoutRequest() {}

    public CheckoutRequest(List<CheckoutItemDto> items, CheckoutCustomerDto customer) {
        this.items = items;
        this.customer = customer;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private List<CheckoutItemDto> items;
        private CheckoutCustomerDto customer;
        public Builder items(List<CheckoutItemDto> items) { this.items = items; return this; }
        public Builder customer(CheckoutCustomerDto customer) { this.customer = customer; return this; }
        public CheckoutRequest build() { return new CheckoutRequest(items, customer); }
    }

    public List<CheckoutItemDto> getItems() { return items; }
    public void setItems(List<CheckoutItemDto> items) { this.items = items; }
    public CheckoutCustomerDto getCustomer() { return customer; }
    public void setCustomer(CheckoutCustomerDto customer) { this.customer = customer; }
}
