/*
 * Copyright (C) 2025  Linked Ideal LLC.[https://linked-ideal.com/]
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package controllers

import com.ideal.linked.common.DeploymentConverter.conf
import com.ideal.linked.toposoid.common.{FeatureType, TRANSVERSAL_STATE, ToposoidUtils, TransversalState}
import com.ideal.linked.toposoid.knowledgebase.featurevector.model.{FeatureVectorIdentifier, FeatureVectorSearchResult, SingleFeatureVectorForSearch}
import com.ideal.linked.toposoid.knowledgebase.image.model.SingleImage
import com.ideal.linked.toposoid.knowledgebase.nlp.model.FeatureVector
import com.ideal.linked.toposoid.knowledgebase.regist.model.{ImageReference, Knowledge, KnowledgeForImage, KnowledgeSentenceSet, PropositionRelation, Reference}
import com.ideal.linked.toposoid.protocol.model.neo4j.Neo4jRecords
import com.ideal.linked.toposoid.vectorizer.FeatureVectorizer
import org.scalatest.{BeforeAndAfter, BeforeAndAfterAll}
import org.scalatestplus.play.PlaySpec
import org.scalatestplus.play.guice.GuiceOneAppPerTest
import play.api.Play.materializer
import play.api.http.Status.OK
import play.api.libs.json.Json
import play.api.test.Helpers.{POST, call, status, _}
import play.api.test.{FakeRequest, _}

import scala.concurrent.duration.Duration
import controllers.TestUtilsEx.uploadImage
import controllers.TestUtilsEx.uploadTable
import com.ideal.linked.toposoid.knowledgebase.regist.model.KnowledgeForTable
import com.ideal.linked.toposoid.knowledgebase.regist.model.TableReference
import controllers.TestUtilsEx.deleteFeatureVector
import controllers.TestUtilsEx.getImageVector
import com.ideal.linked.toposoid.common.security.RsaUtils
import com.ideal.linked.toposoid.protocol.model.redis.KeyValueStoreInfo


/**
 * Add your spec here.
 * You can mock out a whole application including requests, plugins etc.
 *
 * For more information, see https://www.playframework.com/documentation/latest/ScalaTestingWithScalaTest
 */
class HomeControllerSpecEnglish extends PlaySpec with BeforeAndAfter with BeforeAndAfterAll with GuiceOneAppPerTest with Injecting {

  val apiToken = "hauApeYNdWgUg4Td0mT38d/TKx1hWX2QdbRc2kXPRi7iYIW9X+SmhnmivFuiPsLNOzaeIDPCpopZaMQE8JCkAA=="
  val transversalStateOnInitialState = TransversalState(userId="ossuser", username="guest", roleId=0, csrfToken = RsaUtils.encrypt("ossuser"+apiToken))
  val transversalState = TransversalState(userId="ossuser", username="guest", roleId=0, csrfToken = apiToken)
  val transversalStateStr = Json.toJson(transversalState).toString
  override def beforeAll(): Unit = {
    val tokenInfo = KeyValueStoreInfo(identifier = transversalState.userId, key = "TOPOSOID_API_TOKEN", value = "")
    val responseJson = ToposoidUtils.callComponent(
      Json.toJson(tokenInfo).toString(),
      conf.getString("TOPOSOID_IN_MEMORY_DB_WEB_HOST"),
      conf.getString("TOPOSOID_IN_MEMORY_DB_WEB_PORT"),
      "getData",
      transversalStateOnInitialState)    
    ToposoidUtils.callComponent("{}", conf.getString("TOPOSOID_SENTENCE_VECTORDB_ACCESSOR_HOST"), conf.getString("TOPOSOID_SENTENCE_VECTORDB_ACCESSOR_PORT"), "createSchema", transversalState)
    ToposoidUtils.callComponent("{}", conf.getString("TOPOSOID_IMAGE_VECTORDB_ACCESSOR_HOST"), conf.getString("TOPOSOID_IMAGE_VECTORDB_ACCESSOR_PORT"), "createSchema", transversalState)
    ToposoidUtils.callComponent("{}", conf.getString("TOPOSOID_TABLE_VECTORDB_ACCESSOR_HOST"), conf.getString("TOPOSOID_TABLE_VECTORDB_ACCESSOR_PORT"), "createSchema", transversalState)
    TestUtilsEx.deleteNeo4JAllData(transversalState)
  }

  override def afterAll(): Unit = {          
    ToposoidUtils.callComponent("{}", conf.getString("TOPOSOID_SENTENCE_VECTORDB_ACCESSOR_HOST"), conf.getString("TOPOSOID_SENTENCE_VECTORDB_ACCESSOR_PORT"), "createSchema", transversalState)
    ToposoidUtils.callComponent("{}", conf.getString("TOPOSOID_IMAGE_VECTORDB_ACCESSOR_HOST"), conf.getString("TOPOSOID_IMAGE_VECTORDB_ACCESSOR_PORT"), "createSchema", transversalState)
    ToposoidUtils.callComponent("{}", conf.getString("TOPOSOID_TABLE_VECTORDB_ACCESSOR_HOST"), conf.getString("TOPOSOID_TABLE_VECTORDB_ACCESSOR_PORT"), "createSchema", transversalState)
    TestUtilsEx.deleteNeo4JAllData(transversalState)
    val tokenInfo = KeyValueStoreInfo(identifier = transversalState.userId, key = "TOPOSOID_API_TOKEN", value = "")
    val responseJson = ToposoidUtils.callComponent(
      Json.toJson(tokenInfo).toString(),
      conf.getString("TOPOSOID_IN_MEMORY_DB_WEB_HOST"),
      conf.getString("TOPOSOID_IN_MEMORY_DB_WEB_PORT"),
      "removeData",
      transversalState)
  }

  private def deleteFeatureVector(featureVectorIdentifier: FeatureVectorIdentifier, featureType: FeatureType): Unit = {
    val json: String = Json.toJson(featureVectorIdentifier).toString()
    if (featureType.equals(FeatureType.SENTENCE)) {
      ToposoidUtils.callComponent(json, conf.getString("TOPOSOID_SENTENCE_VECTORDB_ACCESSOR_HOST"), conf.getString("TOPOSOID_SENTENCE_VECTORDB_ACCESSOR_PORT"), "delete", transversalState)
    } else if (featureType.equals(FeatureType.IMAGE)) {
      ToposoidUtils.callComponent(json, conf.getString("TOPOSOID_IMAGE_VECTORDB_ACCESSOR_HOST"), conf.getString("TOPOSOID_IMAGE_VECTORDB_ACCESSOR_PORT"), "delete", transversalState)
    }
  }

  private def getImageVector(url: String): FeatureVector = {
    val singleImage = SingleImage(url)
    val json: String = Json.toJson(singleImage).toString()
    val featureVectorJson: String = ToposoidUtils.callComponent(json, conf.getString("TOPOSOID_COMMON_IMAGE_RECOGNITION_HOST"), conf.getString("TOPOSOID_COMMON_IMAGE_RECOGNITION_PORT"), "getFeatureVector", transversalState)
    Json.parse(featureVectorJson).as[FeatureVector]
  }

  "HomeController POST(english KnowledgeSentenceSet)" should {
    "returns an appropriate response" in {
      val controller: HomeController = inject[HomeController]

      val knowledge1 = Knowledge(sentence = "This is premise-1.", lang = "", extentInfoJson = "{}")
      val knowledge2 = Knowledge(sentence = "This is premise-2.", lang = "", extentInfoJson = "{}")
      val reference3 = Reference(url = "", surface = "cats", surfaceIndex = 3, isWholeSentence = false, originalUrlOrReference = "http://images.cocodataset.org/val2017/000000039769.jpg", metaInformations = List.empty[String])
      val imageReference3 = ImageReference(reference = reference3, x = 27, y = 41, width = 287, height = 435)
      val knowledgeForImages3 = uploadImage(KnowledgeForImage(id = "", imageReference = imageReference3), transversalState)
      val knowledge3 = Knowledge(sentence = "There are two cats.", lang = "", extentInfoJson = "{}", knowledgeForImages = List(knowledgeForImages3))

      val reference3a= Reference(url = "", surface = "data", surfaceIndex = 3, isWholeSentence = false, originalUrlOrReference = "https://www.e-stat.go.jp/stat-search/file-download?statInfId=000001086170&fileKind=0", metaInformations = List.empty[String])
      val tableReference3a = TableReference(reference = reference3a, skipHeaderRows= 5, multiHeaderRows=4, sheetNameForExcel="se0101")
      val knowledgeForTable3a = uploadTable(KnowledgeForTable(id = "", tableReference = tableReference3a), transversalState)
      val knowledge3a = Knowledge(sentence = "There is a data.", lang = "", extentInfoJson = "{}", knowledgeForTables=List(knowledgeForTable3a))

      val knowledge4 = Knowledge(sentence = "This is claim-1.", lang = "", extentInfoJson = "{}")
      val knowledge5 = Knowledge(sentence = "This is claim-2.", lang = "", extentInfoJson = "{}")
      val reference6 = Reference(url = "", surface = "dog", surfaceIndex = 3, isWholeSentence = false, originalUrlOrReference = "http://images.cocodataset.org/train2017/000000428746.jpg", metaInformations = List.empty[String])
      val imageReference6 = ImageReference(reference = reference6, x = 435, y = 227, width = 91, height = 69)
      val knowledgeForImages6 = uploadImage(KnowledgeForImage(id = "", imageReference = imageReference6), transversalState)
      val knowledge6 = Knowledge(sentence = "There is a dog", lang = "", extentInfoJson = "{}", knowledgeForImages = List(knowledgeForImages6))

      val reference7 = Reference(url = "", surface = "evidence", surfaceIndex = 2, isWholeSentence = false, originalUrlOrReference = "https://www.e-stat.go.jp/stat-search/file-download?statInfId=000001086171&fileKind=0", metaInformations = List.empty[String])
      val tableReference7 = TableReference(reference = reference7, skipHeaderRows= 8, multiHeaderRows=4, sheetNameForExcel="se0102")
      val knowledgeForTable7 = uploadTable(KnowledgeForTable(id = "", tableReference = tableReference7), transversalState)
      val knowledge7 = Knowledge(sentence = "There is evidence.", lang = "", extentInfoJson = "{}", knowledgeForTables = List(knowledgeForTable7))

      val knowledgeSentenceSet = KnowledgeSentenceSet(
        premiseList = List(knowledge1, knowledge2, knowledge3, knowledge3a),
        premiseLogicRelation = List(PropositionRelation(operator = "AND", sourceIndex = 0, destinationIndex = 1), PropositionRelation(operator = "AND", sourceIndex = 0, destinationIndex = 2), PropositionRelation(operator = "AND", sourceIndex = 0, destinationIndex = 3)),
        claimList = List(knowledge4, knowledge5, knowledge6, knowledge7),
        claimLogicRelation = List(PropositionRelation(operator = "OR", sourceIndex = 0, destinationIndex = 1), PropositionRelation(operator = "AND", sourceIndex = 0, destinationIndex = 2), PropositionRelation(operator = "AND", sourceIndex = 0, destinationIndex = 3))
      )
      val jsonStr = Json.toJson(knowledgeSentenceSet).toString()


      val fr = FakeRequest(POST, "/registerForManual")
        .withHeaders("Content-type" -> "application/json", TRANSVERSAL_STATE.str -> Json.toJson(transversalState).toString())
        .withJsonBody(Json.parse(jsonStr))
      val result = call(controller.registerForManual(), fr)
      status(result) mustBe OK

      Thread.sleep(60000)
      val query = "MATCH x=(:ClaimNode{surface:'claim-1'})-[:LocalEdge]-(:ClaimNode)-[:LocalEdge{logicType:'OR'}]-(:ClaimNode)-[:LocalEdge]-(:ClaimNode{surface:'claim-2'}) return x"
      val queryResult:Neo4jRecords = TestUtilsEx.executeQueryAndReturn(query, transversalState)
      assert(queryResult.records.size == 1)
      val query2 = "MATCH x=(:PremiseNode{surface:'premise-1'})-[:LocalEdge]-(:PremiseNode)-[:LocalEdge{logicType:'AND'}]-(:PremiseNode)-[:LocalEdge]-(:PremiseNode{surface:'premise-2'}) return x"
      val queryResult2:Neo4jRecords = TestUtilsEx.executeQueryAndReturn(query2, transversalState)
      assert(queryResult2.records.size == 1)
      val query3 = "MATCH x=(:PremiseNode{surface:'premise-1'})-[:LocalEdge]-(:PremiseNode)-[:LocalEdge{logicType:'IMP'}]-(:ClaimNode)-[:LocalEdge]-(:ClaimNode{surface:'claim-1'}) return x"
      val queryResult3:Neo4jRecords = TestUtilsEx.executeQueryAndReturn(query3, transversalState)
      assert(queryResult3.records.size == 1)


      val queryResult4: Neo4jRecords = TestUtilsEx.executeQueryAndReturn("MATCH (s:ImageNode{source:'http://images.cocodataset.org/val2017/000000039769.jpg'})-[:ImageEdge]->(t:PremiseNode{surface:'cats'}) RETURN s, t", transversalState)
      assert(queryResult4.records.size == 1)
      val urlCat = queryResult4.records.head.head.value.featureNode.get.url
      val queryResult5: Neo4jRecords = TestUtilsEx.executeQueryAndReturn("MATCH (s:ImageNode{source:'http://images.cocodataset.org/train2017/000000428746.jpg'})-[:ImageEdge]->(t:ClaimNode{surface:'dog'}) RETURN s, t", transversalState)
      assert(queryResult5.records.size == 1)
      val urlDog = queryResult5.records.head.head.value.featureNode.get.url

      val result5: Neo4jRecords = TestUtilsEx.executeQueryAndReturn("MATCH (s:TableNode{source:'https://www.e-stat.go.jp/stat-search/file-download?statInfId=000001086170&fileKind=0'})-[:TableEdge]->(t:PremiseNode{surface:'data'}) RETURN s, t", transversalState)
      val urlTable1 = result5.records.head.head.value.featureNode.get.url
      assert(result5.records.size == 1)
      val result6: Neo4jRecords = TestUtilsEx.executeQueryAndReturn("MATCH (s:TableNode{source:'https://www.e-stat.go.jp/stat-search/file-download?statInfId=000001086171&fileKind=0'})-[:TableEdge]->(t:ClaimNode{surface:'evidence'}) RETURN s, t", transversalState)
      val urlTable2 = result6.records.head.head.value.featureNode.get.url
      assert(result6.records.size == 1)

      val knowledgeSentenceSet2:KnowledgeSentenceSet = Json.parse(jsonStr).as[KnowledgeSentenceSet]
      for(knowledge <- knowledgeSentenceSet2.premiseList:::knowledgeSentenceSet2.claimList){
        val vector = FeatureVectorizer.getSentenceVector(Knowledge(knowledge.sentence, "en_US", "{}"), transversalState)
        val json:String = Json.toJson(SingleFeatureVectorForSearch(vector=vector.vector, num=1)).toString()
        val featureVectorSearchResultJson:String = ToposoidUtils.callComponent(json, conf.getString("TOPOSOID_SENTENCE_VECTORDB_ACCESSOR_HOST"), conf.getString("TOPOSOID_SENTENCE_VECTORDB_ACCESSOR_PORT"), "search", transversalState)
        val result = Json.parse(featureVectorSearchResultJson).as[FeatureVectorSearchResult]
        assert(result.ids.size > 0)
        result.ids.map(x => deleteFeatureVector(x, FeatureType.SENTENCE))

        knowledge.knowledgeForImages.foreach(x => {
          val url: String = x.imageReference.reference.surface match {
            case "cats" => urlCat
            case "dog" => urlDog
            case _ => "BAD URL"
          }
            val vector = this.getImageVector(url)
            val json: String = Json.toJson(SingleFeatureVectorForSearch(vector = vector.vector, num = 1)).toString()
            val featureVectorSearchResultJson: String = ToposoidUtils.callComponent(json, conf.getString("TOPOSOID_IMAGE_VECTORDB_ACCESSOR_HOST"), conf.getString("TOPOSOID_IMAGE_VECTORDB_ACCESSOR_PORT"), "search", transversalState)
            val result = Json.parse(featureVectorSearchResultJson).as[FeatureVectorSearchResult]
            assert(result.ids.size > 0 && result.similarities.head > 0.999)
            result.ids.map(x => deleteFeatureVector(x, FeatureType.IMAGE))
          })

        knowledge.knowledgeForTables.foreach(x => {
        val url: String = x.tableReference.reference.surface match {
          case "data" => urlTable1
          case "evidence" => urlTable2          
          case _ => "BAD URL"
        }
          val vector = TestUtilsEx.getTableVector(url, transversalState)
          val json: String = Json.toJson(SingleFeatureVectorForSearch(vector = vector.vector, num = 1)).toString()
          val featureVectorSearchResultJson: String = ToposoidUtils.callComponent(json, conf.getString("TOPOSOID_TABLE_VECTORDB_ACCESSOR_HOST"), conf.getString("TOPOSOID_TABLE_VECTORDB_ACCESSOR_PORT"), "search", transversalState)
          val result = Json.parse(featureVectorSearchResultJson).as[FeatureVectorSearchResult]
          assert(result.ids.size > 0 && result.similarities.filter(x => x > 0.95).size > 0)
          result.ids.map(x => TestUtilsEx.deleteFeatureVector(x, FeatureType.TABLE, transversalState))
        })
      }

    }
  }

  "HomeController POST(split)" should {
    "returns an appropriate response" in {
      val controller: HomeController = inject[HomeController]
      val jsonStr: String =
        """{
          |    "sentence": "The GrandCanyon was registered as a national park in 1919."
          |}
          |""".stripMargin
      val fr = FakeRequest(POST, "/split")
        .withHeaders("Content-type" -> "application/json", TRANSVERSAL_STATE.str -> Json.toJson(transversalState).toString())
        .withJsonBody(Json.parse(jsonStr))
      val result = call(controller.split(), fr)
      status(result) mustBe OK
      val jsonResult = contentAsJson(result).toString()
      val correctJson = """[{"surface":"GrandCanyon","index":1},{"surface":"park","index":7}]"""
      assert(Json.parse(jsonResult) == Json.parse(correctJson))

    }
  }

}


/*
val jsonStr: String =
  """{
    |	"premiseList": [
    |		{
    |			"sentence": "This is premise-1.",
    |			"lang": "",
    |			"extentInfoJson": "{}",
    |     "isNegativeSentence":false,
    |     "knowledgeForImages": []
    |		},
    |		{
    |			"sentence": "This is premise-2.",
    |			"lang": "",
    |			"extentInfoJson": "{}",
    |     "isNegativeSentence":false,
    |     "knowledgeForImages": []
    |		},
    |		{
    |			"sentence": "There are two cats.",
    |			"lang": "",
    |			"extentInfoJson": "{}",
    |      "isNegativeSentence": false,
    |      "knowledgeForImages":[{
    |                             "id": "",
    |                             "imageReference": {
    |                               "reference": {
    |                                      "url": "",
    |                                      "surface": "cats",
    |                                      "surfaceIndex": 3,
    |                                      "isWholeSentence": false,
    |                                      "originalUrlOrReference": "http://images.cocodataset.org/val2017/000000039769.jpg"},
    |                               "x": 27,
    |                               "y": 41,
    |                               "width": 287,
    |                               "height": 435
    |                               }
    |                            }]
    |		}
    |	],
    |	"premiseLogicRelation": [
    |		{
    |			"operator": "AND",
    |			"sourceIndex": 0,
    |			"destinationIndex": 1
    |		}
    |	],
    |	"claimList": [
    |		{
    |			"sentence": "This is claim-1.",
    |			"lang": "",
    |			"extentInfoJson": "{}",
    |     "isNegativeSentence":false,
    |     "knowledgeForImages": []
    |		},
    |		{
    |			"sentence": "This is claim-2.",
    |			"lang": "",
    |			"extentInfoJson": "{}",
    |     "isNegativeSentence":false,
    |     "knowledgeForImages": []
    |		},
    |		{
    |			"sentence": "There is a dog",
    |			"lang": "",
    |			"extentInfoJson": "{}",
    |      "isNegativeSentence": false,
    |      "knowledgeForImages":[{
    |                             "id": "",
    |                             "imageReference": {
    |                               "reference": {
    |                                      "url": "",
    |                                      "surface": "dog",
    |                                      "surfaceIndex": 3,
    |                                      "isWholeSentence": false,
    |                                      "originalUrlOrReference": "http://images.cocodataset.org/train2017/000000428746.jpg"},
    |                               "x": 435,
    |                               "y": 227,
    |                               "width": 91,
    |                               "height": 69
    |                               }
    |                            }]
    |		}
    |	],
    |	"claimLogicRelation": [
    |		{
    |			"operator": "OR",
    |			"sourceIndex": 0,
    |			"destinationIndex": 1
    |		}
    |	]
    |}""".stripMargin
 */