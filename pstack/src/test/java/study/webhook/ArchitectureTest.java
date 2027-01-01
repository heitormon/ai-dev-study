package study.webhook;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

class ArchitectureTest {

    private static final JavaClasses CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("study.webhook");

    private static final DescribedPredicate<JavaClass> IMPLEMENT_A_PORT =
            new DescribedPredicate<>("implement a type in ..port..") {
                @Override
                public boolean test(JavaClass input) {
                    return input.getAllRawInterfaces().stream()
                            .anyMatch(ArchitectureTest::isPortType);
                }
            };

    @Test
    void domainOnlyDependsOnJavaAndItself() {
        classes()
                .that().resideInAPackage("..domain..")
                .should().onlyDependOnClassesThat().resideInAnyPackage(
                        "java..",
                        "..domain.."
                )
                .because("domain is a closed set. Ports, adapters, and frameworks stay outside.")
                .check(CLASSES);
    }

    @Test
    void portsOnlyDependOnJavaDomainAndThemselves() {
        classes()
                .that().resideInAPackage("..port..")
                .should().onlyDependOnClassesThat().resideInAnyPackage(
                        "java..",
                        "..domain..",
                        "..port.."
                )
                .because("outbound ports speak domain types. Infrastructure implements them later.")
                .check(CLASSES);
    }

    @Test
    void applicationOnlyDependsOnJavaDomainPortsAndItself() {
        classes()
                .that().resideInAPackage("..application..")
                .should().onlyDependOnClassesThat().resideInAnyPackage(
                        "java..",
                        "..domain..",
                        "..port..",
                        "..application.."
                )
                .because("use cases call domain and outbound ports. Adapters and frameworks stay outside.")
                .check(CLASSES);
    }

    @Test
    void httpOnlyDependsOnAllowedPackages() {
        classes()
                .that().resideInAPackage("..http..")
                .should().onlyDependOnClassesThat().resideInAnyPackage(
                        "java..",
                        "jakarta..",
                        "io.micronaut..",
                        "..domain..",
                        "..application..",
                        "..http.."
                )
                .because("HTTP is an inbound adapter. It calls use cases. Ports and infrastructure stay outside.")
                .check(CLASSES);
    }

    @Test
    void configOnlyDependsOnAllowedPackages() {
        classes()
                .that().resideInAPackage("..config..")
                .should().onlyDependOnClassesThat().resideInAnyPackage(
                        "java..",
                        "jakarta..",
                        "io.micronaut..",
                        "..domain..",
                        "..port..",
                        "..application..",
                        "..config.."
                )
                .because("config wires use cases and ports. HTTP and infrastructure stay outside.")
                .check(CLASSES);
    }

    @Test
    void infrastructureOnlyDependsOnAllowedPackages() {
        classes()
                .that().resideInAPackage("..infrastructure..")
                .should().onlyDependOnClassesThat().resideInAnyPackage(
                        "java..",
                        "jakarta..",
                        "io.micronaut..",
                        "com.mongodb..",
                        "org.bson..",
                        "org.reactivestreams..",
                        "..domain..",
                        "..port..",
                        "..config..",
                        "..infrastructure.."
                )
                .because("infrastructure implements ports. It may use domain, config, the framework, MongoDB, and BSON.")
                .check(CLASSES);
    }

    @Test
    void onlyApplicationConfigAndInfrastructureAccessPorts() {
        noClasses()
                .that().resideOutsideOfPackages("..application..", "..port..", "..config..", "..infrastructure..")
                .should().dependOnClassesThat().resideInAPackage("..port..")
                .because("only use cases call outbound ports. Config wires them. Infrastructure implements them.")
                .check(CLASSES);
    }

    @Test
    void portImplementationsLiveInInfrastructure() {
        classes()
                .that(IMPLEMENT_A_PORT)
                .should().resideInAPackage("..infrastructure..")
                .because("outbound adapters live in infrastructure. A new implementation belongs there.")
                .check(CLASSES);
    }

    @Test
    void coreLayersDoNotDependOnPortImplementations() {
        noClasses()
                .that().resideInAnyPackage("..domain..", "..port..", "..application..", "..http..")
                .should().dependOnClassesThat(IMPLEMENT_A_PORT)
                .because("core layers depend on port interfaces. Concrete adapters stay behind those interfaces.")
                .check(CLASSES);
    }

    @Test
    void layersOutsideHttpDoNotDependOnHttp() {
        noClasses()
                .that().resideOutsideOfPackage("..http..")
                .should().dependOnClassesThat().resideInAPackage("..http..")
                .because("HTTP DTOs stay in the inbound adapter. Domain, ports, use cases, and infrastructure do not import them.")
                .check(CLASSES);
    }

    @Test
    void domainAndPortsAreNotBoundToFrameworkAnnotations() {
        noClasses()
                .that().resideInAnyPackage("..domain..", "..port..", "..application..")
                .should().beAnnotatedWith("io.micronaut.serde.annotation.Serdeable")
                .orShould().beAnnotatedWith("io.micronaut.context.annotation.ConfigurationProperties")
                .orShould().beAnnotatedWith("jakarta.inject.Singleton")
                .because("framework annotations belong in adapters and config.")
                .check(CLASSES);
    }

    private static boolean isPortType(JavaClass type) {
        String pkg = type.getPackageName();
        return pkg.endsWith(".port") || pkg.contains(".port.");
    }

    @Test
    void methodsDoNotAcceptOptionalParameters() {
        methods()
                .should(notHaveOptionalParameters())
                .because("Optional is a return type. Callers pass a value, a second method, or a nullable boundary type.")
                .check(CLASSES);
    }

    private static ArchCondition<JavaMethod> notHaveOptionalParameters() {
        return new ArchCondition<>("not declare Optional parameters") {
            @Override
            public void check(JavaMethod method, ConditionEvents events) {
                boolean hasOptional = method.getRawParameterTypes().stream()
                        .anyMatch(type -> type.isEquivalentTo(Optional.class));
                if (hasOptional) {
                    events.add(SimpleConditionEvent.violated(
                            method,
                            method.getFullName() + " declares an Optional parameter"
                    ));
                }
            }
        };
    }

    @Test
    void controllersLiveInHttp() {
        classes()
                .that().haveSimpleNameEndingWith("Controller")
                .should().resideInAPackage("..http..")
                .because("HTTP entry points stay in the inbound adapter package.")
                .check(CLASSES);
    }
}
