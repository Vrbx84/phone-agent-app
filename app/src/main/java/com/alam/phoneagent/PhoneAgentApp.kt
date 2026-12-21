package com.alam.phoneagent

import android.app.Application
import com.alam.phoneagent.accessibility.TargetAppGuard
import com.alam.phoneagent.agent.AgentLoop
import com.alam.phoneagent.llm.ProviderRepository
import com.alam.phoneagent.llm.UniversalLlmClient
import com.alam.phoneagent.security.SecureKeyStore

class PhoneAgentApp : Application() {

    lateinit var secureKeyStore: SecureKeyStore
        private set

    lateinit var providerRepository: ProviderRepository
        private set

    lateinit var llmClient: UniversalLlmClient
        private set

    lateinit var targetAppGuard: TargetAppGuard
        private set

    lateinit var agentLoop: AgentLoop
        private set

    override fun onCreate() {
        super.onCreate()
        secureKeyStore = SecureKeyStore(this)
        providerRepository = ProviderRepository(this, secureKeyStore)
        llmClient = UniversalLlmClient()
        targetAppGuard = TargetAppGuard(this)
        agentLoop = AgentLoop(this, providerRepository, llmClient, targetAppGuard)
    }
}
