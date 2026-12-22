package org.springframework.boot.context.properties;
import java.lang.annotation.*;
@Retention(RetentionPolicy.RUNTIME) @Target(ElementType.TYPE) public @interface ConfigurationProperties { String value() default ""; String prefix() default ""; }
