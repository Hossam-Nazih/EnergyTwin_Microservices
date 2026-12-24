// At Jenkins start: (re)create the "energytwin" pipeline job. It reads the Jenkinsfile from the GitHub repository,
// so every build shows its commit and the list of changes, and Jenkins checks the repository for new commits.
import jenkins.model.Jenkins
import hudson.plugins.git.BranchSpec
import hudson.plugins.git.GitSCM
import hudson.triggers.SCMTrigger
import org.jenkinsci.plugins.workflow.job.WorkflowJob
import org.jenkinsci.plugins.workflow.cps.CpsScmFlowDefinition

def repoUrl = System.getenv("GIT_REPO_URL") ?: "https://github.com/Hossam-Nazih/EnergyTwin_Microservices.git"
def branch  = System.getenv("GIT_BRANCH")  ?: "*/main"

def jenkins = Jenkins.get()
def job = jenkins.getItem("energytwin") ?: jenkins.createProject(WorkflowJob, "energytwin")
def scm = new GitSCM(GitSCM.createRepoList(repoUrl, null), [new BranchSpec(branch)], null, null, [])
def definition = new CpsScmFlowDefinition(scm, "Jenkinsfile")
definition.setLightweight(true)
job.definition = definition
// add each trigger only once (this script runs at every Jenkins start)
def hasTrigger = { String cls -> job.triggers.values().any { it.class.name == cls } }
if (!hasTrigger('hudson.triggers.SCMTrigger')) {
    job.addTrigger(new SCMTrigger("H/2 * * * *"))      // look for new commits every 2 minutes
}
// webhook: a push on GitHub starts the build at once (needs the GitHub plugin and a public URL for /github-webhook/);
// polling above stays as a backup
try {
    if (!hasTrigger('com.cloudbees.jenkins.GitHubPushTrigger')) {
        job.addTrigger(Class.forName("com.cloudbees.jenkins.GitHubPushTrigger", true, jenkins.pluginManager.uberClassLoader).getDeclaredConstructor().newInstance())
    }
} catch (Throwable ignored) { println("GitHub plugin not installed: webhook trigger skipped") }
job.save()
if (job.lastBuild == null) {
    job.scheduleBuild2(30)
}
