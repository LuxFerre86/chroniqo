package com.luxferre.chroniqo.architecture;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;

import jakarta.persistence.Entity;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noMethods;

/**
 * Architecture tests enforcing the layering rules of the application
 * (api → service → repository, no JPA entities at the API boundary).
 *
 * <p>Covered rules: controllers must not access repositories directly,
 * services must not know about controllers, controller signatures must stay
 * free of JPA entities (API responses map to DTOs instead), and repositories
 * are only reachable from services and configuration. Only production
 * classes are analyzed.
 *
 * @author Luxferre86
 * @since 24.12.2026
 */
@AnalyzeClasses(packages = "com.luxferre.chroniqo", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchUnitLayerRulesTest {

    // JPA entities are identified by annotation, not by package, so that plain
    // model enums (e.g. AbsenceType) stay usable at the API boundary.
    private static final DescribedPredicate<JavaClass> JPA_ENTITIES = new DescribedPredicate<>("JPA entities") {
        @Override
        public boolean test(JavaClass javaClass) {
            return javaClass.isAnnotatedWith(Entity.class);
        }
    };

    @ArchTest
    static final ArchRule controllersMustNotAccessRepositories =
            noClasses()
                    .that().resideInAPackage("..api.controller..")
                    .should().dependOnClassesThat().resideInAPackage("..repository..");

    @ArchTest
    static final ArchRule servicesMustNotKnowControllers =
            noClasses()
                    .that().resideInAPackage("..service..")
                    .should().dependOnClassesThat().resideInAPackage("..api.controller..");

    @ArchTest
    static final ArchRule controllerMethodsMustNotReturnEntities =
            noMethods()
                    .that().areDeclaredInClassesThat().resideInAPackage("..api.controller..")
                    .should().haveRawReturnType(JPA_ENTITIES);

    @ArchTest
    static final ArchRule controllerMethodsMustNotAcceptEntities =
            noMethods()
                    .that().areDeclaredInClassesThat().resideInAPackage("..api.controller..")
                    .should(notHaveEntityParameters());

    @ArchTest
    static final ArchRule repositoriesAreOnlyAccessibleFromServicesAndConfig =
            classes()
                    .that().resideInAPackage("..repository..")
                    .should().onlyHaveDependentClassesThat()
                    .resideInAnyPackage("..service..", "..config..", "..repository..");

    private static ArchCondition<JavaMethod> notHaveEntityParameters() {
        return new ArchCondition<>("not have JPA entities as parameter types") {
            @Override
            public void check(JavaMethod method, ConditionEvents events) {
                for (JavaClass parameterType : method.getRawParameterTypes()) {
                    if (JPA_ENTITIES.test(parameterType)) {
                        events.add(SimpleConditionEvent.violated(method, String.format(
                                "%s binds JPA entity %s as parameter",
                                method.getDescription(), parameterType.getName())));
                    }
                }
            }
        };
    }
}
