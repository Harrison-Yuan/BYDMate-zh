@file:Suppress("MatchingDeclarationName") // Compatibility typealiases for extracted data.charging layer

package com.dika.app.agent

// Zero-overhead typealias shims keeping existing callers and tests in com.dika.app.agent
// source-compatible after the charging data layer moved to com.dika.app.data.charging.
typealias ChargerSource = com.dika.app.data.charging.ChargerSource
typealias StationStatus = com.dika.app.data.charging.StationStatus
typealias StationConnector = com.dika.app.data.charging.StationConnector
typealias ChargerConnector = com.dika.app.data.charging.ChargerConnector
typealias ChargerStation = com.dika.app.data.charging.ChargerStation
typealias ChargerSearchClient = com.dika.app.data.charging.ChargerSearchClient

internal typealias LatLon = com.dika.app.data.charging.LatLon
internal typealias ChargerWhere = com.dika.app.data.charging.ChargerWhere
internal typealias RelPosition = com.dika.app.data.charging.RelPosition
internal typealias AheadOutcome = com.dika.app.data.charging.AheadOutcome
internal typealias ConnectorSummary = com.dika.app.data.charging.ConnectorSummary
internal typealias ChargerPick = com.dika.app.data.charging.ChargerPick
internal typealias ChargerChoice = com.dika.app.data.charging.ChargerChoice
internal typealias ChargerSelection = com.dika.app.data.charging.ChargerSelection
internal typealias MapBadAnswer = com.dika.app.data.charging.MapBadAnswer
