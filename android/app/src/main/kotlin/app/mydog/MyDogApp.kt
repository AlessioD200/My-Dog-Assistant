package app.mydog

import android.app.Application
import app.mydog.data.AppRepository
import app.mydog.domain.BreedCatalog
import app.mydog.domain.DailyFact
import app.mydog.domain.FoodKnowledgeBase
import app.mydog.network.FoodCheckApi
import app.mydog.network.WeatherApi
import app.mydog.notifications.NotificationHelper

class MyDogApp : Application() {
  lateinit var repository: AppRepository
    private set

  lateinit var knowledgeBase: FoodKnowledgeBase
    private set

  val api: FoodCheckApi by lazy { FoodCheckApi() }

  val weatherApi: WeatherApi by lazy { WeatherApi() }

  override fun onCreate() {
    super.onCreate()
    knowledgeBase =
      FoodKnowledgeBase.fromJson(assets.open("foods.json").bufferedReader().use { it.readText() })
    BreedCatalog.load(assets.open("breeds.json").bufferedReader().use { it.readText() })
    DailyFact.load(assets.open("facts.json").bufferedReader().use { it.readText() })
    repository = AppRepository(this)
    NotificationHelper.createChannels(this)
  }
}
