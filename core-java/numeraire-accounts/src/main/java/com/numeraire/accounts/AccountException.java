package com.numeraire.accounts;

/** An operation refused by the account: closed, blocked, wrong currency, still holding money. */
public class AccountException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public AccountException(String message) {
        super(message);
    }
}
