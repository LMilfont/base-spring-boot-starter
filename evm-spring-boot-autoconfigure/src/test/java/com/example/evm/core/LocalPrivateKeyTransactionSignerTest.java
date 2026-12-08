package com.example.evm.core;

import java.math.BigInteger;
import java.security.GeneralSecurityException;

import org.junit.jupiter.api.Test;
import org.web3j.crypto.Credentials;
import org.web3j.crypto.Keys;
import org.web3j.crypto.RawTransaction;
import org.web3j.crypto.SignedRawTransaction;
import org.web3j.crypto.TransactionDecoder;
import org.web3j.crypto.transaction.type.Transaction1559;
import org.web3j.crypto.transaction.type.TransactionType;

import static org.assertj.core.api.Assertions.assertThat;

class LocalPrivateKeyTransactionSignerTest {

    private static final String RECIPIENT = "0x1111111111111111111111111111111111111111";

    private static final String DATA = "0xa9059cbb";

    @Test
    void exposesTheCredentialsAddress() throws GeneralSecurityException {
        Credentials credentials = Credentials.create(Keys.createEcKeyPair());
        LocalPrivateKeyTransactionSigner signer = new LocalPrivateKeyTransactionSigner(credentials);

        assertThat(signer.getAddress()).isEqualTo(credentials.getAddress());
    }

    @Test
    void signsLegacyTransactions() throws GeneralSecurityException {
        LocalPrivateKeyTransactionSigner signer = signer();
        EvmTransactionRequest request = EvmTransactionRequest.legacy(84532L, BigInteger.ZERO,
                BigInteger.valueOf(1_000_000_000L), BigInteger.valueOf(21_000), RECIPIENT,
                BigInteger.ZERO, DATA);

        RawTransaction decoded = TransactionDecoder.decode(signer.signTransaction(request));

        assertThat(decoded.getType()).isEqualTo(TransactionType.LEGACY);
        assertThat(decoded.getNonce()).isEqualTo(BigInteger.ZERO);
        assertThat(decoded.getGasPrice()).isEqualTo(BigInteger.valueOf(1_000_000_000L));
        assertThat(decoded.getGasLimit()).isEqualTo(BigInteger.valueOf(21_000));
        assertThat(decoded.getTo()).isEqualTo(RECIPIENT);
        assertThat(decoded.getValue()).isEqualTo(BigInteger.ZERO);
        assertThat(decoded.getData()).isEqualTo("a9059cbb");
        assertThat(((SignedRawTransaction) decoded).getSignatureData()).isNotNull();
    }

    @Test
    void signsEip1559Transactions() throws GeneralSecurityException {
        LocalPrivateKeyTransactionSigner signer = signer();
        EvmTransactionRequest request = EvmTransactionRequest.eip1559(84532L, BigInteger.ONE,
                BigInteger.valueOf(2_000_000L), BigInteger.valueOf(30_000_000_000L),
                BigInteger.valueOf(21_000), RECIPIENT, BigInteger.TEN, DATA);

        RawTransaction decoded = TransactionDecoder.decode(signer.signTransaction(request));

        assertThat(decoded.getType()).isEqualTo(TransactionType.EIP1559);
        assertThat(decoded.getNonce()).isEqualTo(BigInteger.ONE);
        assertThat(decoded.getGasLimit()).isEqualTo(BigInteger.valueOf(21_000));
        assertThat(decoded.getTo()).isEqualTo(RECIPIENT);
        assertThat(decoded.getValue()).isEqualTo(BigInteger.TEN);
        assertThat(decoded.getData()).isEqualTo("a9059cbb");
        Transaction1559 transaction = (Transaction1559) decoded.getTransaction();
        assertThat(transaction.getMaxPriorityFeePerGas()).isEqualTo(BigInteger.valueOf(2_000_000L));
        assertThat(transaction.getMaxFeePerGas()).isEqualTo(BigInteger.valueOf(30_000_000_000L));
        assertThat(((SignedRawTransaction) decoded).getSignatureData()).isNotNull();
    }

    private static LocalPrivateKeyTransactionSigner signer() throws GeneralSecurityException {
        return new LocalPrivateKeyTransactionSigner(Credentials.create(Keys.createEcKeyPair()));
    }
}
