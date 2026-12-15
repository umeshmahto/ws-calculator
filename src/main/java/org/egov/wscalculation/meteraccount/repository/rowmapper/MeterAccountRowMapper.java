package org.egov.wscalculation.meteraccount.repository.rowmapper;

import java.sql.ResultSet;
import java.sql.SQLException;

import org.egov.wscalculation.meteraccount.model.MeterAccount;
import org.egov.wscalculation.web.models.AuditDetails;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;

@Component
public class MeterAccountRowMapper implements RowMapper<MeterAccount> {

    @Override
    public MeterAccount mapRow(ResultSet rs, int rowNum) throws SQLException {
        AuditDetails auditDetails = AuditDetails.builder()
                .createdBy(rs.getString("createdby"))
                .createdTime(nullableLong(rs, "createdtime"))
                .lastModifiedBy(rs.getString("lastmodifiedby"))
                .lastModifiedTime(nullableLong(rs, "lastmodifiedtime"))
                .build();

        return MeterAccount.builder()
                .id(rs.getString("id"))
                .tenantId(rs.getString("tenantid"))
                .connectionNo(rs.getString("connectionno"))
                .oldConnectionNo(rs.getString("oldconnectionno"))
                .consumerName(rs.getString("consumername"))
                .consumerAddress(rs.getString("consumeraddress"))
                .categoryCode(rs.getString("categorycode"))
                .mobileNumber(rs.getString("mobilenumber"))
                .meterNumber(rs.getString("meternumber"))
                .meterModel(rs.getString("metermodel"))
                .meterInstallationDate(nullableLong(rs, "meterinstallationdate"))
                .accountActivationDate(nullableLong(rs, "accountactivationdate"))
                .zoneLocation(rs.getString("zonelocation"))
                .meterReaderKey(rs.getString("meterreaderkey"))
                .accountStatus(rs.getString("accountstatus"))
                .auditDetails(auditDetails)
                .build();
    }

    private Long nullableLong(ResultSet rs, String column) throws SQLException {
        long value = rs.getLong(column);
        return rs.wasNull() ? null : value;
    }
}
