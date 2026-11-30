package cn.edu.scut.chatbot.engine.intake

import cn.edu.scut.chatbot.engine.session.AgentSessionMapper
import cn.edu.scut.chatbot.engine.task.TaskCoordinator
import cn.edu.scut.chatbot.engine.task.TaskMapper
import cn.edu.scut.chatbot.memory.persona.PersonaMapper
import cn.edu.scut.chatbot.memory.persona.PersonaResolver
import org.springframework.context.ApplicationEventPublisher
import spock.lang.Specification

import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class GroupAdminFacadeSetInServiceTest extends Specification {

    GroupMapper groupMapper = Mock()
    GroupConfigMapper groupConfigMapper = Mock()
    GroupPersonaHistoryMapper personaHistoryMapper = Mock()
    TaskMapper taskMapper = Mock()
    TaskCoordinator taskCoordinator = Mock()
    AgentSessionMapper sessionMapper = Mock()
    PersonaMapper personaMapper = Mock()
    PersonaResolver personaResolver = Mock()
    ApplicationEventPublisher eventPublisher = Mock()
    Clock clock = Clock.fixed(Instant.parse("2026-11-30T02:00:00Z"), ZoneOffset.UTC)

    GroupAdminFacadeImpl facade = new GroupAdminFacadeImpl(
            groupMapper,
            groupConfigMapper,
            personaHistoryMapper,
            taskMapper,
            taskCoordinator,
            sessionMapper,
            personaMapper,
            personaResolver,
            eventPublisher,
            clock
    )

    def "DISCOVERED 群首次加入服务名单时同步激活为 ACTIVE"() {
        given:
        def group = new GroupDO()
        group.setPlatform("onebot-v11")
        group.setBotId("1871758526")
        group.setGroupId("867060717")
        group.setLifecycle(GroupDO.LIFECYCLE_DISCOVERED)
        group.setInService(0)
        groupMapper.selectByGroup("onebot-v11", "1871758526", "867060717") >> group

        when:
        facade.setInService("onebot-v11", "1871758526", "867060717", true)

        then:
        1 * groupMapper.updateInService("onebot-v11", "1871758526", "867060717", 1)
        1 * groupMapper.updateLifecycle("onebot-v11", "1871758526", "867060717", GroupDO.LIFECYCLE_ACTIVE)
        1 * eventPublisher.publishEvent(_)
    }

    def "PAUSED 群开启服务名单时不越权覆盖 lifecycle"() {
        given:
        def group = new GroupDO()
        group.setPlatform("onebot-v11")
        group.setBotId("1871758526")
        group.setGroupId("867060717")
        group.setLifecycle(GroupDO.LIFECYCLE_PAUSED)
        group.setInService(0)
        groupMapper.selectByGroup("onebot-v11", "1871758526", "867060717") >> group

        when:
        facade.setInService("onebot-v11", "1871758526", "867060717", true)

        then:
        1 * groupMapper.updateInService("onebot-v11", "1871758526", "867060717", 1)
        0 * groupMapper.updateLifecycle(_, _, _, _)
        1 * eventPublisher.publishEvent(_)
    }

    def "ACTIVE 群移出服务名单时只更新 in_service 不改动 lifecycle"() {
        given:
        def group = new GroupDO()
        group.setPlatform("onebot-v11")
        group.setBotId("1871758526")
        group.setGroupId("867060717")
        group.setLifecycle(GroupDO.LIFECYCLE_ACTIVE)
        group.setInService(1)
        groupMapper.selectByGroup("onebot-v11", "1871758526", "867060717") >> group

        when:
        facade.setInService("onebot-v11", "1871758526", "867060717", false)

        then:
        1 * groupMapper.updateInService("onebot-v11", "1871758526", "867060717", 0)
        0 * groupMapper.updateLifecycle(_, _, _, _)
        1 * eventPublisher.publishEvent(_)
    }
}
