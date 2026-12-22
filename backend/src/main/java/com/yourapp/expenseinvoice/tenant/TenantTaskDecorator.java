package com.yourapp.expenseinvoice.tenant;

import org.springframework.core.task.TaskDecorator;

/** Carries the submitting thread's tenant into the worker thread, and restores it afterwards. */
public class TenantTaskDecorator implements TaskDecorator {

    @Override
    public Runnable decorate(Runnable task) {
        return TenantContext.wrap(task);
    }
}
