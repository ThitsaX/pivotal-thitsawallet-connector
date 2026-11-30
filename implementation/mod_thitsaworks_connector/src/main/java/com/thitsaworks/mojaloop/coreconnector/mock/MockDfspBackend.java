/*
 * Copyright (c) 2024-2026 ThitsaWorks Pte. Ltd.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.thitsaworks.mojaloop.coreconnector.mock;

import com.thitsaworks.mojaloop.coreconnector.PivotalConfiguration;
import com.thitsaworks.mojaloop.coreconnector.component.exception.ThitsaConnectCustomException;
import com.thitsaworks.mojaloop.coreconnector.component.mojaloop.ErrorCode;
import com.thitsaworks.mojaloop.coreconnector.fspiop.model.Extension;
import com.thitsaworks.mojaloop.coreconnector.fspiop.model.ExtensionList;
import com.thitsaworks.mojaloop.coreconnector.fspiop.model.TransactionInitiatorType;
import com.thitsaworks.mojaloop.coreconnector.payload.fspclient.ConfirmationForTransfer;
import com.thitsaworks.mojaloop.coreconnector.payload.fspclient.DoQuote;
import com.thitsaworks.mojaloop.coreconnector.payload.fspclient.LookUp;
import com.thitsaworks.mojaloop.coreconnector.payload.fspclient.ReservationForTransfer;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@Component
public class MockDfspBackend {

    private final PivotalConfiguration.Settings settings;

    private final MockDfspStore store;

    public MockDfspBackend(PivotalConfiguration.Settings settings, MockDfspStore store) {

        this.settings = settings;
        this.store = store;
    }

    public LookUp.Response lookUp(LookUp.Request request) throws ThitsaConnectCustomException {

        if (request.getIdType() == null) {
            throw error(ErrorCode.MISSING_MANDATORY_ELEMENT, "Required field missing");
        }

        MockDfspData.Party party = this.store
                                       .findParty(
                                           request.getIdType().getValue(),
                                           request.getIdValue(),
                                           request.getIdSubValue())
                                       .orElseThrow(() -> error(
                                           ErrorCode.GENERIC_ID_NOT_FOUND, "ID not found"));

        LookUp.Response response = new LookUp.Response();
        response.setType(TransactionInitiatorType.CONSUMER.toString());
        response.setIdType(request.getIdType());
        response.setIdValue(party.idValue());
        response.setIdSubValue(party.idSubValue());
        response.setDisplayName(party.displayName());
        response.setFirstName(party.firstName());
        response.setMiddleName(party.middleName());
        response.setLastName(party.lastName());
        response.setDateOfBirth(party.dateOfBirth());
        response.setFspId(this.settings.getConnectorId());
        response.setExtensionList(toExtensionList(party.extensionList()));
        response.setSupportedCurrencies(this.settings.getSupportedCurrencies());

        return response;
    }

    public DoQuote.Response quote(DoQuote.Request request) throws ThitsaConnectCustomException {

        if (request == null || request.getAmount() == null) {
            throw error(ErrorCode.MISSING_MANDATORY_ELEMENT, "Required field missing");
        }

        String fee = new BigDecimal(request.getAmount())
                         .multiply(this.store.getFeeMultiplier())
                         .setScale(0, RoundingMode.FLOOR)
                         .toPlainString();

        DoQuote.Response response = new DoQuote.Response();
        response.setQuoteId(request.getQuotedId());
        response.setTransactionId(request.getTransactionId());
        response.setTransferAmount(request.getAmount());
        response.setTransferAmountCurrency(request.getCurrency());
        response.setPayeeFspFeeAmount(fee);
        response.setPayeeFspFeeAmountCurrency(request.getCurrency());
        response.setPayeeFspCommissionAmount(fee);
        response.setPayeeFspCommissionAmountCurrency(request.getCurrency());
        response.setExtensionList(request.getExtensionList());

        return response;
    }

    public ReservationForTransfer.Response reserve(ReservationForTransfer.Request request) {

        ReservationForTransfer.Response response = new ReservationForTransfer.Response();
        response.setHomeTransactionId(request.getTransferId());

        return response;
    }

    public ConfirmationForTransfer.Response confirm(ConfirmationForTransfer.Request request) {

        ConfirmationForTransfer.Response response = new ConfirmationForTransfer.Response();
        response.setHomeTransactionId(
            StringUtils.hasText(request.getHomeTransactionId()) ? request.getHomeTransactionId() :
                request.getTransferId());

        return response;
    }

    private static ExtensionList toExtensionList(List<MockDfspData.Extension> extensions) {

        if (extensions == null || extensions.isEmpty()) {
            return null;
        }

        ExtensionList extensionList = new ExtensionList();

        for (MockDfspData.Extension item : extensions) {
            Extension extension = new Extension();
            extension.setKey(item.key());
            extension.setValue(item.value());
            extensionList.addExtensionItem(extension);
        }

        return extensionList;
    }

    private static ThitsaConnectCustomException error(ErrorCode code, String description) {

        return new ThitsaConnectCustomException(
            code.getStatusCode() + ":" + code.getDefaultMessage() + ":" + description);
    }

}
