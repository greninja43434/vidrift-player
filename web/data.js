// VidRift catalog shared by the home screen. Artwork comes from the public
// GitHub repo (app/src/main/res/drawable-nodpi) so no image upload is needed.
(function () {
  var ART_BASE =
    'https://raw.githubusercontent.com/greninja43434/vidrift-player/main/app/src/main/res/drawable-nodpi/';

  function item(id, title, meta, year, kind, art, embedUrl, subtitle) {
    return {
      id: id,
      title: title,
      meta: meta,
      year: year,
      kind: kind,
      image: ART_BASE + art + '.jpg',
      baseUrl: embedUrl,
      subtitle: subtitle
    };
  }

  var ITEMS = [
    item('inception', 'Inception', 'Film', 2010, 'MOVIE', 'art_inception',
      'https://embed.vidrift.net/embed/movie/27205', 'Movie'),
    item('rings_of_power', 'The Rings of Power', 'Series · S1 E1', 2022, 'SERIES', 'art_rings_of_power',
      'https://embed.vidrift.net/embed/tv/84773/1/1', 'Season 1 · Episode 1'),
    item('attack_on_titan', 'Attack on Titan', 'Series · S1 E1', 2013, 'SERIES', 'art_attack_on_titan',
      'https://embed.vidrift.net/embed/tv/1429/1/1', 'Season 1 · Episode 1'),
    item('one_piece', 'One Piece', 'Anime · Ep 150', 1999, 'ANIME', 'art_one_piece',
      'https://embed.vidrift.net/embed/anilist/21/150', 'Anime · Episode 150'),
    item('fight_club', 'Fight Club', 'Film', 1999, 'MOVIE', 'art_fight_club',
      'https://embed.vidrift.net/embed/movie/550', 'Movie'),
    item('demon_slayer', 'Demon Slayer', 'Anime · S1 E1', 2019, 'ANIME', 'art_demon_slayer',
      'https://embed.vidrift.net/embed/tv/85937/1/1', 'Season 1 · Episode 1'),
    item('sintel', 'Sintel', 'Film', 2010, 'MOVIE', 'art_sintel',
      'https://embed.vidrift.net/embed/movie/45745', 'Movie'),
    item('interstellar', 'Interstellar', 'Film', 2014, 'MOVIE', 'art_interstellar',
      'https://embed.vidrift.net/embed/movie/157336', 'Movie'),
    item('stranger_things', 'Stranger Things', 'Series · S1 E1', 2016, 'SERIES', 'art_stranger_things',
      'https://embed.vidrift.net/embed/tv/66732/1/1', 'Season 1 · Episode 1'),
    item('the_last_of_us', 'The Last of Us', 'Series · S1 E1', 2023, 'SERIES', 'art_last_of_us',
      'https://embed.vidrift.net/embed/tv/100088/1/1', 'Season 1 · Episode 1')
  ];

  window.VR_DATA = {
    items: ITEMS,
    featuredIds: ['inception', 'rings_of_power', 'attack_on_titan', 'one_piece'],
    startWatchingIds: ['rings_of_power', 'inception']
  };
})();
