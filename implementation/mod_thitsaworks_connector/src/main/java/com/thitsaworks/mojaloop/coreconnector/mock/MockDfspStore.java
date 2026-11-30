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

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.thitsaworks.mojaloop.coreconnector.PivotalConfiguration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

@Component
public class MockDfspStore {

    private static final Logger LOG = LoggerFactory.getLogger(MockDfspStore.class);

    private static final TypeReference<List<MockDfspData.Party>> PARTY_LIST = new TypeReference<>() { };

    private static final Path PARTIES_DIR = Path.of("/opt/app/mock");

    private final ObjectMapper objectMapper;

    private final BigDecimal feeMultiplier;

    private final String connectorId;

    private final Path dataFile;

    private final List<MockDfspData.Party> parties = new ArrayList<>();

    public MockDfspStore(PivotalConfiguration.Settings settings, ObjectMapper objectMapper) {

        this.objectMapper = objectMapper;
        this.feeMultiplier = settings.getMockFeeMultiplier();
        this.connectorId = settings.getConnectorId();
        this.dataFile = PARTIES_DIR.resolve(this.connectorId + ".json");

        if (!Boolean.TRUE.equals(settings.getIsMock())) {
            return;
        }

        if (Files.isReadable(this.dataFile)) {
            this.parties.addAll(read(this.dataFile));
        } else {
            LOG.warn(
                "No mock parties file at '{}'. Starting with no parties; CRUD will create the file.",
                this.dataFile);
        }

        LOG.info(
            "Mock DFSP {} loaded {} parties from '{}' with fee multiplier {}", this.connectorId,
            this.parties.size(), this.dataFile, this.feeMultiplier.toPlainString());
    }

    public BigDecimal getFeeMultiplier() {

        return this.feeMultiplier;
    }

    public synchronized Optional<MockDfspData.Party> findParty(String idType, String idValue,
                                                               String idSubValue) {

        return this.parties
                   .stream()
                   .filter(party -> matches(party, idType, idValue, idSubValue))
                   .findFirst();
    }

    public synchronized List<MockDfspData.Party> findAll() {

        return List.copyOf(this.parties);
    }

    public synchronized List<String> listDfspIds() {

        if (!Files.isDirectory(PARTIES_DIR)) {
            return List.of();
        }

        try (Stream<Path> files = Files.list(PARTIES_DIR)) {
            return files
                       .filter(path -> path.getFileName().toString().endsWith(".json"))
                       .map(path -> path.getFileName().toString().replaceFirst("\\.json$", ""))
                       .sorted()
                       .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(
                "Cannot list mock DFSP files in '" + PARTIES_DIR + "'", e);
        }
    }

    public synchronized boolean create(MockDfspData.Party party) {

        if (findParty(party.idType(), party.idValue(), party.idSubValue()).isPresent()) {
            return false;
        }

        this.parties.add(party);
        save(this.dataFile, this.parties);

        return true;
    }

    public synchronized boolean createDfsp(String dfspId,
                                           List<MockDfspData.Party> initialParties) {

        if (!StringUtils.hasText(dfspId)) {
            return false;
        }

        Path file = PARTIES_DIR.resolve(dfspId + ".json");

        if (Files.exists(file)) {
            return false;
        }

        List<MockDfspData.Party> content =
            initialParties == null ? List.of() : List.copyOf(initialParties);
        save(file, content);

        if (dfspId.equals(this.connectorId)) {
            this.parties.clear();
            this.parties.addAll(content);
        }

        return true;
    }

    public synchronized void update(String idType, String idValue, String idSubValue,
                                    MockDfspData.Party changes) {

        for (int i = 0; i < this.parties.size(); i++) {
            MockDfspData.Party existing = this.parties.get(i);

            if (!matches(existing, idType, idValue, idSubValue)) {
                continue;
            }

            this.parties.set(
                i,
                new MockDfspData.Party(
                    changes.displayName(),
                    changes.firstName(),
                    changes.middleName(),
                    changes.lastName(),
                    changes.dateOfBirth(),
                    existing.idType(),
                    existing.idValue(),
                    existing.idSubValue(),
                    changes.extensionList() != null ? changes.extensionList() :
                        existing.extensionList()));
            save(this.dataFile, this.parties);

            return;
        }
    }

    public synchronized void delete(String idType, String idValue, String idSubValue) {

        if (this.parties.removeIf(party -> matches(party, idType, idValue, idSubValue))) {
            save(this.dataFile, this.parties);
        }
    }

    private static boolean matches(MockDfspData.Party party, String idType, String idValue,
                                   String idSubValue) {

        if (idType == null || idValue == null) {
            return false;
        }

        if (!idType.equals(party.idType()) || !idValue.equals(party.idValue())) {
            return false;
        }

        if (!StringUtils.hasText(idSubValue)) {
            return !StringUtils.hasText(party.idSubValue());
        }

        return idSubValue.equals(party.idSubValue());
    }

    private void save(Path file, List<MockDfspData.Party> content) {

        try {
            Path folder = file.toAbsolutePath().getParent();
            Files.createDirectories(folder);
            Path temp = Files.createTempFile(folder, file.getFileName().toString(), ".tmp");
            this.objectMapper.writerWithDefaultPrettyPrinter().writeValue(temp.toFile(), content);
            Files.move(
                temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot save mock parties to '" + file + "'", e);
        }
    }

    private List<MockDfspData.Party> read(Path file) {

        try {
            List<MockDfspData.Party> parsed = this.objectMapper.readValue(
                file.toFile(), PARTY_LIST);

            return parsed == null ? List.of() : parsed.stream().filter(Objects::nonNull).toList();
        } catch (IOException e) {
            throw new IllegalStateException(
                "Mock parties file '" + file + "' is not a valid JSON array: " + e.getMessage(), e);
        }
    }

}
