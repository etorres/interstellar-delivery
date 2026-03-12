package es.eriktorr
package interstellar.domain.models

final case class StarMap(
    planets: Map[String, Planet],
):
  def ++(other: StarMap): StarMap =
    StarMap(planets ++ other.planets)
