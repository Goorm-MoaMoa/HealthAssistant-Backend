package MoaMoa.example.HealthAssistant.annotation;

import java.lang.annotation.*;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface AdminAuditLog {
    String moduleCode();
    String moduleName();
    String actionType();
}
