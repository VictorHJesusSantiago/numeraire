package com.numeraire.iso20022.schema;

/**
 * The constraint sets for the messages this platform produces.
 *
 * <p>Each is the published message definition's own constraints, written out. The lengths and the
 * patterns are not choices: {@code Max35Text} is thirty-five characters because the definition says
 * so, and a BIC pattern is the one the registry publishes.
 *
 * <p>They are here rather than inline in each message class so that a message and its schema can
 * disagree — which is the point. A schema derived from the code it validates checks nothing.
 */
public final class Schemas {

    /** The BIC pattern the registry publishes. */
    public static final String BIC_PATTERN = "[A-Z]{6,6}[A-Z2-9][A-NP-Z0-9]([A-Z0-9]{3,3}){0,1}";

    /** IBAN: two letters, two digits, up to thirty alphanumerics. */
    public static final String IBAN_PATTERN = "[A-Z]{2,2}[0-9]{2,2}[a-zA-Z0-9]{1,30}";

    /** An ISO 20022 amount: up to eighteen digits with up to five decimals. */
    public static final String AMOUNT_PATTERN = "[0-9]{1,18}(\\.[0-9]{1,5})?";

    private Schemas() {
    }

    /** pacs.008.001.08 — customer credit transfer. */
    public static Schema pacs008() {
        return new Schema("pacs.008.001.08")
                .required("FIToFICstmrCdtTrf")
                .required("FIToFICstmrCdtTrf/GrpHdr/MsgId")
                .maxLength("FIToFICstmrCdtTrf/GrpHdr/MsgId", 35)
                .required("FIToFICstmrCdtTrf/GrpHdr/CreDtTm")
                .required("FIToFICstmrCdtTrf/GrpHdr/NbOfTxs")
                .occurs("FIToFICstmrCdtTrf", "CdtTrfTxInf", 1, 100_000)
                .required("FIToFICstmrCdtTrf/CdtTrfTxInf/PmtId/EndToEndId")
                .maxLength("FIToFICstmrCdtTrf/CdtTrfTxInf/PmtId/EndToEndId", 35)
                .required("FIToFICstmrCdtTrf/CdtTrfTxInf/IntrBkSttlmAmt")
                .attributeRequired("FIToFICstmrCdtTrf/CdtTrfTxInf/IntrBkSttlmAmt", "Ccy")
                .matches("FIToFICstmrCdtTrf/CdtTrfTxInf/IntrBkSttlmAmt", AMOUNT_PATTERN,
                        "up to eighteen digits with up to five decimals")
                .required("FIToFICstmrCdtTrf/CdtTrfTxInf/IntrBkSttlmDt")
                .required("FIToFICstmrCdtTrf/CdtTrfTxInf/Cdtr/Nm")
                .maxLength("FIToFICstmrCdtTrf/CdtTrfTxInf/Cdtr/Nm", 140)
                .maxLength("FIToFICstmrCdtTrf/CdtTrfTxInf/RmtInf/Ustrd", 140)
                .oneOf("FIToFICstmrCdtTrf/CdtTrfTxInf/ChrgBr", "DEBT", "CRED", "SHAR", "SLEV")
                .matches("FIToFICstmrCdtTrf/CdtTrfTxInf/CdtrAgt/FinInstnId/BICFI",
                        BIC_PATTERN, "a BIC")
                .matches("FIToFICstmrCdtTrf/CdtTrfTxInf/CdtrAcct/Id/IBAN", IBAN_PATTERN, "an IBAN");
    }

    /** pacs.002.001.10 — payment status report. */
    public static Schema pacs002() {
        return new Schema("pacs.002.001.10")
                .required("FIToFIPmtStsRpt")
                .required("FIToFIPmtStsRpt/GrpHdr/MsgId")
                .maxLength("FIToFIPmtStsRpt/GrpHdr/MsgId", 35)
                .required("FIToFIPmtStsRpt/GrpHdr/CreDtTm")
                .occurs("FIToFIPmtStsRpt", "TxInfAndSts", 1, 100_000)
                .required("FIToFIPmtStsRpt/TxInfAndSts/OrgnlEndToEndId")
                .maxLength("FIToFIPmtStsRpt/TxInfAndSts/OrgnlEndToEndId", 35)
                .required("FIToFIPmtStsRpt/TxInfAndSts/TxSts")
                .oneOf("FIToFIPmtStsRpt/TxInfAndSts/TxSts",
                        "ACSC", "ACTC", "ACCP", "ACSP", "RJCT", "PDNG", "CANC")
                .maxLength("FIToFIPmtStsRpt/TxInfAndSts/StsRsnInf/Rsn/Cd", 4)
                .maxLength("FIToFIPmtStsRpt/TxInfAndSts/StsRsnInf/AddtlInf", 105);
    }

    /** pacs.004.001.09 — payment return. */
    public static Schema pacs004() {
        return new Schema("pacs.004.001.09")
                .required("PmtRtr")
                .required("PmtRtr/GrpHdr/MsgId")
                .maxLength("PmtRtr/GrpHdr/MsgId", 35)
                .required("PmtRtr/TxInf/RtrId")
                .maxLength("PmtRtr/TxInf/RtrId", 35)
                .required("PmtRtr/TxInf/OrgnlEndToEndId")
                .required("PmtRtr/TxInf/RtrdIntrBkSttlmAmt")
                .attributeRequired("PmtRtr/TxInf/RtrdIntrBkSttlmAmt", "Ccy")
                .matches("PmtRtr/TxInf/RtrdIntrBkSttlmAmt", AMOUNT_PATTERN,
                        "up to eighteen digits with up to five decimals")
                .required("PmtRtr/TxInf/IntrBkSttlmDt")
                .maxLength("PmtRtr/TxInf/RtrRsnInf/Rsn/Cd", 4);
    }

    /** camt.053.001.08 — bank to customer statement. */
    public static Schema camt053() {
        return new Schema("camt.053.001.08")
                .required("BkToCstmrStmt")
                .required("BkToCstmrStmt/GrpHdr/MsgId")
                .maxLength("BkToCstmrStmt/GrpHdr/MsgId", 35)
                .required("BkToCstmrStmt/Stmt/Id")
                .required("BkToCstmrStmt/Stmt/Acct/Id/IBAN")
                .matches("BkToCstmrStmt/Stmt/Acct/Id/IBAN", IBAN_PATTERN, "an IBAN")
                .required("BkToCstmrStmt/Stmt/Acct/Ccy")
                .matches("BkToCstmrStmt/Stmt/Acct/Ccy", "[A-Z]{3,3}", "an ISO 4217 code")
                // A statement without both balances is not reconcilable, which is the whole point
                // of the message.
                .occurs("BkToCstmrStmt/Stmt", "Bal", 2, 10);
    }

    /** camt.054.001.08 — debit and credit notification. */
    public static Schema camt054() {
        return new Schema("camt.054.001.08")
                .required("BkToCstmrDbtCdtNtfctn")
                .required("BkToCstmrDbtCdtNtfctn/GrpHdr/MsgId")
                .maxLength("BkToCstmrDbtCdtNtfctn/GrpHdr/MsgId", 35)
                .required("BkToCstmrDbtCdtNtfctn/Ntfctn/Id")
                .required("BkToCstmrDbtCdtNtfctn/Ntfctn/Acct/Id/IBAN")
                .matches("BkToCstmrDbtCdtNtfctn/Ntfctn/Acct/Id/IBAN", IBAN_PATTERN, "an IBAN")
                // A notification with no entries notifies nothing, and it has no balances at all.
                .occurs("BkToCstmrDbtCdtNtfctn/Ntfctn", "Ntry", 1, 100_000)
                .occurs("BkToCstmrDbtCdtNtfctn/Ntfctn", "Bal", 0, 0);
    }

    /** pain.001.001.09 — customer credit transfer initiation. */
    public static Schema pain001() {
        return new Schema("pain.001.001.09")
                .required("CstmrCdtTrfInitn")
                .required("CstmrCdtTrfInitn/GrpHdr/MsgId")
                .maxLength("CstmrCdtTrfInitn/GrpHdr/MsgId", 35)
                .required("CstmrCdtTrfInitn/GrpHdr/CreDtTm")
                .required("CstmrCdtTrfInitn/GrpHdr/NbOfTxs")
                .required("CstmrCdtTrfInitn/GrpHdr/CtrlSum")
                .required("CstmrCdtTrfInitn/PmtInf/PmtInfId")
                .required("CstmrCdtTrfInitn/PmtInf/PmtMtd")
                .oneOf("CstmrCdtTrfInitn/PmtInf/PmtMtd", "TRF", "TRA", "CHK")
                // A request, not a settlement: the date is when the customer wants it done.
                .required("CstmrCdtTrfInitn/PmtInf/ReqdExctnDt")
                .required("CstmrCdtTrfInitn/PmtInf/Dbtr/Nm")
                .maxLength("CstmrCdtTrfInitn/PmtInf/Dbtr/Nm", 140)
                .occurs("CstmrCdtTrfInitn/PmtInf", "CdtTrfTxInf", 1, 100_000)
                .required("CstmrCdtTrfInitn/PmtInf/CdtTrfTxInf/PmtId/EndToEndId")
                .maxLength("CstmrCdtTrfInitn/PmtInf/CdtTrfTxInf/PmtId/EndToEndId", 35)
                .required("CstmrCdtTrfInitn/PmtInf/CdtTrfTxInf/Amt/InstdAmt")
                .attributeRequired("CstmrCdtTrfInitn/PmtInf/CdtTrfTxInf/Amt/InstdAmt", "Ccy")
                .required("CstmrCdtTrfInitn/PmtInf/CdtTrfTxInf/Cdtr/Nm");
    }

    /** camt.052.001.08 — intraday account report. */
    public static Schema camt052() {
        return new Schema("camt.052.001.08")
                .required("BkToCstmrAcctRpt")
                .required("BkToCstmrAcctRpt/GrpHdr/MsgId")
                .maxLength("BkToCstmrAcctRpt/GrpHdr/MsgId", 35)
                .required("BkToCstmrAcctRpt/Rpt/Id")
                .required("BkToCstmrAcctRpt/Rpt/Acct/Id/IBAN")
                .matches("BkToCstmrAcctRpt/Rpt/Acct/Id/IBAN", IBAN_PATTERN, "an IBAN")
                .required("BkToCstmrAcctRpt/Rpt/Acct/Ccy")
                // Unlike a statement, an intraday report is not required to close a period, so it
                // carries an opening and an interim balance rather than two struck ones.
                .occurs("BkToCstmrAcctRpt/Rpt", "Bal", 1, 10);
    }

    /** camt.056.001.08 — payment cancellation request. */
    public static Schema camt056() {
        return new Schema("camt.056.001.08")
                .required("FIToFIPmtCxlReq")
                .required("FIToFIPmtCxlReq/Assgnmt/Id")
                .maxLength("FIToFIPmtCxlReq/Assgnmt/Id", 35)
                .required("FIToFIPmtCxlReq/Assgnmt/CreDtTm")
                // The case identifier is what the camt.029 answers. Without it the reply is
                // orphaned.
                .required("FIToFIPmtCxlReq/Case/Id")
                .maxLength("FIToFIPmtCxlReq/Case/Id", 35)
                .required("FIToFIPmtCxlReq/Undrlyg/TxInf/OrgnlEndToEndId")
                .required("FIToFIPmtCxlReq/Undrlyg/TxInf/CxlRsnInf/Rsn/Cd")
                .oneOf("FIToFIPmtCxlReq/Undrlyg/TxInf/CxlRsnInf/Rsn/Cd",
                        "DUPL", "TECH", "FRAD", "CUST", "AGNT", "CURR", "UPAY", "CUTA");
    }

    /** camt.029.001.09 — resolution of investigation. */
    public static Schema camt029() {
        return new Schema("camt.029.001.09")
                .required("RsltnOfInvstgtn")
                .required("RsltnOfInvstgtn/Assgnmt/Id")
                .maxLength("RsltnOfInvstgtn/Assgnmt/Id", 35)
                .required("RsltnOfInvstgtn/Assgnmt/CreDtTm")
                .required("RsltnOfInvstgtn/Case/Id")
                .required("RsltnOfInvstgtn/Sts/Conf")
                .oneOf("RsltnOfInvstgtn/Sts/Conf", "CNCL", "RJCR", "PDCR", "ACVA", "PECR");
    }
}
