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

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@ConditionalOnProperty(
    name = "isMock",
    havingValue = "true")
public class MockPartiesController {

    private static final MockDfspData.ApiError MISSING_ID_VALUE = new MockDfspData.ApiError(
        "3102", "ID not supplied");

    private static final MockDfspData.ApiError ID_NOT_UNIQUE = new MockDfspData.ApiError(
        "2000", "ID is already registered");

    private final MockDfspStore store;

    public MockPartiesController(MockDfspStore store) {

        this.store = store;
    }

    @GetMapping("/repository/parties")
    public List<MockDfspData.Party> readParties() {

        return this.store.findAll();
    }

    @PostMapping("/repository/parties")
    public ResponseEntity<Object> createParty(@RequestBody MockDfspData.Party party) {

        if (party == null || !StringUtils.hasText(party.idType()) ||
                !StringUtils.hasText(party.idValue())) {
            return ResponseEntity.badRequest().body(MISSING_ID_VALUE);
        }

        if (!this.store.create(party)) {
            return ResponseEntity.internalServerError().body(ID_NOT_UNIQUE);
        }

        return ResponseEntity.noContent().build();
    }

    @GetMapping("/repository/parties/{idType}/{idValue}")
    public ResponseEntity<MockDfspData.Party> readParty(@PathVariable("idType") String idType,
                                                        @PathVariable("idValue") String idValue) {

        return this.store
                   .findParty(idType, idValue)
                   .map(ResponseEntity::ok)
                   .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PutMapping("/repository/parties/{idType}/{idValue}")
    public ResponseEntity<Void> updateParty(@PathVariable("idType") String idType,
                                            @PathVariable("idValue") String idValue,
                                            @RequestBody MockDfspData.Party party) {

        this.store.update(idType, idValue, party);

        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/repository/parties/{idType}/{idValue}")
    public ResponseEntity<Void> deleteParty(@PathVariable("idType") String idType,
                                            @PathVariable("idValue") String idValue) {

        this.store.delete(idType, idValue);

        return ResponseEntity.noContent().build();
    }

    @GetMapping("/repository/dfsps")
    public List<String> listDfsps() {

        return this.store.listDfspIds();
    }

    @PostMapping("/repository/dfsps/{dfspId}")
    public ResponseEntity<Object> createDfsp(@PathVariable("dfspId") String dfspId,
                                             @RequestBody(required = false)
                                             List<MockDfspData.Party> parties) {

        if (!StringUtils.hasText(dfspId)) {
            return ResponseEntity.badRequest().body(MISSING_ID_VALUE);
        }

        if (!this.store.createDfsp(dfspId, parties == null ? List.of() : parties)) {
            return ResponseEntity.internalServerError().body(ID_NOT_UNIQUE);
        }

        return ResponseEntity.noContent().build();
    }

}
