// At Jenkins start: (re)create the "energytwin" pipeline job from the mounted Jenkinsfile.
import jenkins.model.Jenkins
import org.jenkinsci.plugins.workflow.job.WorkflowJob
import org.jenkinsci.plugins.workflow.cps.CpsFlowDefinition

def jenkins = Jenkins.get()
def job = jenkins.getItem("energytwin") ?: jenkins.createProject(WorkflowJob, "energytwin")
job.definition = new CpsFlowDefinition(new File("/src/Jenkinsfile").getText("UTF-8"), true)
job.save()
if (job.lastBuild == null) {
    job.scheduleBuild2(30)
}
