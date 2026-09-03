package com.numeraire.cards.iso8583;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Field 18: the merchant category code, and the two decisions that actually hang off it.
 *
 * <p>There are close to a thousand MCCs and reproducing all of them would be a phone book. What a
 * card platform needs from the table is not the list; it is the classification, and there are two
 * that change money:
 *
 * <ul>
 *   <li><b>Quasi-cash.</b> A handful of categories are purchases in message shape and cash in
 *       substance: buying chips at a casino, wiring money, buying foreign currency, funding a
 *       betting account. They are priced as cash advances — <b>no interest-free period</b>, a
 *       withdrawal fee, and a separate lower limit. A platform that classifies them by transaction
 *       type alone prices them as purchases and gives an interest-free loan to someone who walked
 *       out with banknotes.
 *   <li><b>Restricted.</b> Categories a given product may not be used in at all. A corporate card
 *       that pays for gambling is a compliance finding, and a payroll or benefits card is legally
 *       restricted to its purpose in Brazil — a vale-refeição card is not valid at a jeweller, and
 *       the restriction lives here.
 * </ul>
 *
 * <p>Everything else — interchange tiers, rewards categories, dispute rights — is built on the same
 * code, but these two are the ones where getting it wrong is a direct financial loss rather than a
 * misreported statistic.
 */
public enum MerchantCategory {

    /** 4829 — money transfer. Cash in substance. */
    MONEY_TRANSFER(4829, "Transferência de dinheiro", Risk.QUASI_CASH),
    /** 6010 — manual cash disbursement at a bank counter. */
    MANUAL_CASH(6010, "Saque manual em agência", Risk.QUASI_CASH),
    /** 6011 — automated cash disbursement. An ATM. */
    ATM_CASH(6011, "Saque em caixa eletrônico", Risk.QUASI_CASH),
    /** 6012 — financial institution merchandise and services. */
    FINANCIAL_INSTITUTION(6012, "Instituição financeira", Risk.STANDARD),
    /** 6051 — foreign currency, money orders, travellers cheques, crypto. */
    QUASI_CASH_FOREIGN_CURRENCY(6051, "Moeda estrangeira e ordens de pagamento", Risk.QUASI_CASH),
    /** 6211 — securities. Buying an investment with a card is a cash advance. */
    SECURITIES(6211, "Corretoras e títulos", Risk.QUASI_CASH),
    /** 6540 — funding a stored-value account. */
    STORED_VALUE_LOAD(6540, "Carga de conta pré-paga", Risk.QUASI_CASH),
    /** 7995 — betting, lottery, casino gaming chips. Cash, and restricted for many products. */
    GAMBLING(7995, "Apostas e jogos", Risk.RESTRICTED),
    /** 7801 — online gambling. */
    ONLINE_GAMBLING(7801, "Jogos de azar online", Risk.RESTRICTED),
    /** 7802 — horse and dog racing. */
    RACING(7802, "Corridas de cavalos e cães", Risk.RESTRICTED),
    /** 5993 — cigars and tobacco. Restricted on benefits products. */
    TOBACCO(5993, "Tabacaria", Risk.RESTRICTED),
    /** 5921 — off-licence, package stores, beer, wine and liquor. */
    LIQUOR(5921, "Bebidas alcoólicas", Risk.RESTRICTED),

    /** 5411 — grocers and supermarkets. The category a vale-alimentação card exists for. */
    GROCERY(5411, "Supermercados", Risk.STANDARD),
    /** 5412 — convenience stores. */
    CONVENIENCE_STORE(5412, "Lojas de conveniência", Risk.STANDARD),
    /** 5499 — speciality food shops. */
    SPECIALITY_FOOD(5499, "Alimentos especializados", Risk.STANDARD),
    /** 5812 — eating places and restaurants. Vale-refeição, and tip tolerance applies. */
    RESTAURANT(5812, "Restaurantes", Risk.STANDARD),
    /** 5813 — bars and drinking places. */
    BAR(5813, "Bares", Risk.STANDARD),
    /** 5814 — fast food. */
    FAST_FOOD(5814, "Fast food", Risk.STANDARD),
    /** 5541 — service stations. */
    FUEL(5541, "Postos de combustível", Risk.STANDARD),
    /** 5542 — automated fuel dispensers. Pre-authorised, then cleared for the real amount. */
    AUTOMATED_FUEL(5542, "Bomba automática de combustível", Risk.STANDARD),
    /** 5912 — pharmacies. */
    PHARMACY(5912, "Farmácias", Risk.STANDARD),
    /** 4111 — local transit. */
    TRANSIT(4111, "Transporte urbano", Risk.STANDARD),
    /** 4121 — taxis and ride hailing. */
    TAXI(4121, "Táxis e aplicativos", Risk.STANDARD),
    /** 4511 — airlines. Deferred delivery, so a long dispute window. */
    AIRLINE(4511, "Companhias aéreas", Risk.STANDARD),
    /** 7011 — hotels. Incremental authorisations live here. */
    HOTEL(7011, "Hotéis", Risk.STANDARD),
    /** 7512 — car rental. */
    CAR_RENTAL(7512, "Aluguel de veículos", Risk.STANDARD),
    /** 5311 — department stores. */
    DEPARTMENT_STORE(5311, "Lojas de departamento", Risk.STANDARD),
    /** 5732 — electronics. */
    ELECTRONICS(5732, "Eletrônicos", Risk.STANDARD),
    /** 5944 — jewellery. High value, high fraud, and barred on benefits cards. */
    JEWELLERY(5944, "Joalherias", Risk.HIGH_RISK),
    /** 5967 — inbound telemarketing. Chronic dispute source. */
    TELEMARKETING(5967, "Telemarketing", Risk.HIGH_RISK),
    /** 5968 — subscriptions sold by direct marketing. */
    SUBSCRIPTION(5968, "Assinaturas por marketing direto", Risk.HIGH_RISK),
    /** 5399 — general merchandise. */
    GENERAL_MERCHANDISE(5399, "Comércio em geral", Risk.STANDARD),
    /** 8011 — doctors. */
    MEDICAL(8011, "Médicos", Risk.STANDARD),
    /** 8220 — universities and schools. */
    EDUCATION(8220, "Instituições de ensino", Risk.STANDARD),
    /** 8398 — charities. */
    CHARITY(8398, "Organizações beneficentes", Risk.STANDARD),
    /** 4900 — utilities. */
    UTILITIES(4900, "Serviços públicos", Risk.STANDARD);

    /** What the category means for pricing and permission. */
    public enum Risk {
        /** An ordinary purchase. */
        STANDARD,

        /** A purchase in message shape and cash in substance. Priced as a cash advance. */
        QUASI_CASH,

        /** Elevated dispute or fraud rates. Allowed, watched. */
        HIGH_RISK,

        /** Categories some products may not be used in at all. Also quasi-cash where gambling. */
        RESTRICTED
    }

    /** What a card is for, which decides what it may buy. */
    public enum Product {
        /** An ordinary credit card. */
        CREDIT,
        /** An ordinary debit card. */
        DEBIT,
        /** A corporate card. No gambling. */
        CORPORATE,
        /** Vale-refeição. Restaurants and bars only, by law. */
        MEAL_VOUCHER,
        /** Vale-alimentação. Food retail only, by law. */
        FOOD_VOUCHER,
        /** Fuel card. Service stations only. */
        FUEL_CARD
    }

    private static final Map<Integer, MerchantCategory> BY_CODE = new LinkedHashMap<>();

    static {
        for (MerchantCategory value : values()) {
            MerchantCategory clash = BY_CODE.put(value.code, value);
            if (clash != null) {
                throw new IllegalStateException(
                        "two categories share " + value.code + ": " + clash + " and " + value);
            }
        }
    }

    private final int code;
    private final String description;
    private final Risk risk;

    MerchantCategory(int code, String description, Risk risk) {
        this.code = code;
        this.description = description;
        this.risk = risk;
    }

    /** The four digits that travel in field 18. */
    public int code() {
        return code;
    }

    public String description() {
        return description;
    }

    public Risk risk() {
        return risk;
    }

    /**
     * Whether this is cash wearing a purchase's clothes.
     *
     * <p>Gambling counts: chips are cash, and a betting account funded by card is a withdrawal.
     */
    public boolean isQuasiCash() {
        return risk == Risk.QUASI_CASH || this == GAMBLING || this == ONLINE_GAMBLING;
    }

    /**
     * Whether a purchase here earns the interest-free period on a credit card.
     *
     * <p>It does not if it is cash, which is the whole reason the classification exists. Cash
     * accrues interest from the day it is taken.
     */
    public boolean earnsInterestFreePeriod() {
        return !isQuasiCash();
    }

    /**
     * Whether a given product may transact here.
     *
     * <p>The benefit cards are the strict ones and the restriction is statutory, not a policy a
     * customer can ask to have lifted: vale-refeição buys meals, vale-alimentação buys groceries,
     * and neither buys jewellery.
     */
    public boolean isAllowedFor(Product product) {
        return switch (product) {
            case MEAL_VOUCHER -> this == RESTAURANT || this == BAR || this == FAST_FOOD;
            case FOOD_VOUCHER -> this == GROCERY || this == CONVENIENCE_STORE
                    || this == SPECIALITY_FOOD;
            case FUEL_CARD -> this == FUEL || this == AUTOMATED_FUEL;
            case CORPORATE -> risk != Risk.RESTRICTED;
            case CREDIT, DEBIT -> true;
        };
    }

    /**
     * Why a product was refused here, for the message the cardholder sees.
     *
     * <p>Empty when it is allowed. "Cartão restrito" on a receipt tells a customer nothing; naming
     * the category and the product tells them why their meal card did not buy a television.
     */
    public Optional<String> refusalFor(Product product) {
        if (isAllowedFor(product)) {
            return Optional.empty();
        }
        return Optional.of(description + " não é um estabelecimento aceito para este cartão");
    }

    public static Optional<MerchantCategory> of(int code) {
        return Optional.ofNullable(BY_CODE.get(code));
    }

    /**
     * The classification for a code this table does not carry.
     *
     * <p>Unknown is {@code STANDARD}, deliberately. The alternative — treating anything unlisted as
     * restricted — declines ordinary shops the table simply has not got round to, and a decline at
     * a supermarket is a worse failure than pricing one obscure quasi-cash merchant as a purchase.
     * The restricted list is the exception and it has to be explicit to be one.
     */
    public static Risk riskOf(int code) {
        return of(code).map(MerchantCategory::risk).orElse(Risk.STANDARD);
    }

    @Override
    public String toString() {
        return code + " " + description;
    }
}
