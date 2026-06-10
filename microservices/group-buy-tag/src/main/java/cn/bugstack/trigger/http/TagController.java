package cn.bugstack.trigger.http;

import cn.bugstack.api.response.Response;
import cn.bugstack.domain.tag.service.ITagService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;

/**
 * 标签服务 HTTP 入口：触发人群批次圈选任务。
 * 原单体由定时任务/运营后台触发，微服务化后独立为标签服务对外提供。
 *
 * @author bugstack 微服务化
 */
@Slf4j
@RestController
@CrossOrigin("*")
@RequestMapping("/api/v1/tag/")
public class TagController {

    @Resource
    private ITagService tagService;

    /**
     * 执行人群标签批次任务：按 tagId+batchId 圈选目标人群，写入人群明细表并刷新 Redis bitmap，
     * 供活动服务在试算时判定用户是否命中人群可见。
     *
     * 测试：
     * curl -X POST "http://localhost:8097/api/v1/tag/exec_tag_batch_job?tagId=10001&batchId=10001"
     *
     * @param tagId   人群标签ID
     * @param batchId 批次ID
     * @return 执行结果
     */
    @RequestMapping(value = "exec_tag_batch_job", method = RequestMethod.POST)
    public Response<Boolean> execTagBatchJob(@RequestParam String tagId, @RequestParam String batchId) {
        try {
            log.info("人群标签批次任务开始 tagId:{} batchId:{}", tagId, batchId);
            tagService.execTagBatchJob(tagId, batchId);
            log.info("人群标签批次任务完成 tagId:{} batchId:{}", tagId, batchId);
            return Response.<Boolean>builder()
                    .code("0000")
                    .info("调用成功")
                    .data(true)
                    .build();
        } catch (Exception e) {
            log.error("人群标签批次任务失败 tagId:{} batchId:{}", tagId, batchId, e);
            return Response.<Boolean>builder()
                    .code("0001")
                    .info("调用失败")
                    .data(false)
                    .build();
        }
    }

}
