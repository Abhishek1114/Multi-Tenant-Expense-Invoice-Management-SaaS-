package com.yourapp.expenseinvoice.notification;

/** Delivery channel. Add an HTTP provider as another implementation and select it with app.mail.provider. */
interface EmailSender {
    void send(EmailComposer.Mail mail) throws Exception;
}
