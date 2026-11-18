package MoaMoa.example.HealthAssistant.dto.admin;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Set;
import java.util.UUID;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "RDS와 Cognito 간 계정 정합성 불일치 감사 리포트")
public class CognitoMismatchReportDto {

    private int totalRdsUsers;
    private int totalCognitoUsers;
    private int missingInCognitoCount;
    private int uuidSubMismatchCount;
    private int onlyInCognitoCount;
    private List<RdsMismatchItem> rdsMismatches;
    private List<CognitoOnlyItem> onlyInCognito;

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RdsMismatchItem {
        private UUID userId;
        private String email;
        private String nickname;
        private String status;
        private Set<String> roles;
        private String mismatchType;
        private String cognitoSub;
        private String cognitoUsername;
        private Boolean cognitoEnabled;
        private String cognitoStatus;
        private RelatedRecordCounts relatedCounts;
    }

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RelatedRecordCounts {
        private long notices;
        private long inquiries;
        private long inquiryComments;
        private long inbodyRecords;
        private long wearableMetrics;
        private long analysisResults;
        private long fatigueRecords;
        private long coachingMessages;
    }

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CognitoOnlyItem {
        private String cognitoSub;
        private String cognitoUsername;
        private String email;
        private Boolean enabled;
        private String cognitoStatus;
    }
}
