package com.yourapp.expenseinvoice.expense;

import com.yourapp.expenseinvoice.auth.CurrentUser;
import com.yourapp.expenseinvoice.user.Role;

/** Single place that adapts the Phase 1 CurrentUser principal to an Actor (adjust here if its accessors differ). */
public final class Actors {
    private Actors() {}

    public static Actor of(CurrentUser user) {
        return new Actor(user.userId(), Role.valueOf(String.valueOf(user.role())));
    }
}
